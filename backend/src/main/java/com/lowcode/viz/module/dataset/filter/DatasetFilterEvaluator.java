package com.lowcode.viz.module.dataset.filter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.dataset.dto.FilterRuleRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 数据集「数据过滤规则」表达式引擎（手写解析器，不依赖 SpEL / 脚本引擎）。
 *
 * <p>语法：数字/字符串/布尔/null 字面量，{@code + - * / %}、{@code > >= < <= == !=}、
 * {@code && || !}、括号，以及 contains/startsWith/endsWith/like/in/isNull/notNull/
 * lower/upper/len/abs/round/number/string 函数（大小写不敏感）。</p>
 *
 * <p>求值约定：</p>
 * <ul>
 *     <li>最终结果按布尔解释：true、非 0 数字、非空字符串为通过；false/0/空串/null 不通过；</li>
 *     <li>null 参与除 isNull/notNull 之外的比较一律不通过；</li>
 *     <li>字段名大小写不敏感；字段不存在时整条规则不通过（不报错）；</li>
 *     <li>多条规则之间为 AND，enabled=false 的规则忽略。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatasetFilterEvaluator {

    /** 规则数量上限 */
    public static final int MAX_RULES = 10;

    /** 规则名称长度上限 */
    public static final int MAX_NAME_LENGTH = 50;

    /** 表达式长度上限 */
    public static final int MAX_EXPRESSION_LENGTH = 500;

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final ObjectMapper objectMapper;

    // ------------------------------------------------------------------
    // 对外 API
    // ------------------------------------------------------------------

    /** 校验规则集合：数量、名称/表达式长度与语法；空集合合法。 */
    public void validateRules(List<FilterRuleRequest> rules) {
        compileAll(rules);
    }

    /**
     * 应用规则：返回所有启用规则均通过的行；字段缺失的规则视为不通过。
     */
    public List<Map<String, Object>> filter(List<FilterRuleRequest> rules, List<Map<String, Object>> rows) {
        List<CompiledRule> compiled = compileAll(rules);
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        if (compiled.isEmpty()) {
            return new ArrayList<>(rows);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            boolean passed = true;
            for (CompiledRule rule : compiled) {
                if (!rule.enabled) {
                    continue;
                }
                if (!matches(rule, row)) {
                    passed = false;
                    break;
                }
            }
            if (passed) {
                result.add(row);
            }
        }
        return result;
    }

    /** 单条规则求值（测试/调试用）：语法错误抛 400。 */
    public boolean evaluate(String expression, Map<String, Object> row) {
        return evaluate("表达式", expression, row);
    }

    /** 单条规则求值，错误信息使用给定规则名。 */
    public boolean evaluate(String ruleName, String expression, Map<String, Object> row) {
        CompiledRule rule = compile(ruleName, expression, true);
        return matches(rule, row);
    }

    /** 序列化规则为 JSON（空集合返回 null，便于列存 NULL）。 */
    public String writeRules(List<FilterRuleRequest> rules) {
        if (rules == null || rules.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(rules);
        } catch (Exception e) {
            throw new BusinessException("过滤规则序列化失败：" + e.getMessage());
        }
    }

    /** 反序列化规则；空值/格式错误时返回空集合（不阻断详情查询）。 */
    public List<FilterRuleRequest> readRules(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<FilterRuleRequest> rules = objectMapper.readValue(json, new TypeReference<>() {
            });
            return rules == null ? new ArrayList<>() : rules;
        } catch (Exception e) {
            log.warn("过滤规则反序列化失败，按无规则处理: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    // ------------------------------------------------------------------
    // 编译
    // ------------------------------------------------------------------

    private List<CompiledRule> compileAll(List<FilterRuleRequest> rules) {
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        if (rules.size() > MAX_RULES) {
            throw new BusinessException("过滤规则最多 " + MAX_RULES + " 条");
        }
        List<CompiledRule> compiled = new ArrayList<>(rules.size());
        for (FilterRuleRequest rule : rules) {
            if (rule == null) {
                throw new BusinessException("过滤规则不能为空");
            }
            String rawName = rule.getName();
            if (rawName != null && rawName.length() > MAX_NAME_LENGTH) {
                throw new BusinessException("过滤规则名称不能超过 " + MAX_NAME_LENGTH + " 个字符");
            }
            String name = StringUtils.hasText(rawName) ? rawName.trim() : "未命名规则";
            String expression = rule.getExpression();
            if (expression != null && expression.length() > MAX_EXPRESSION_LENGTH) {
                throw new BusinessException("过滤规则「" + name + "」表达式不能超过 "
                        + MAX_EXPRESSION_LENGTH + " 个字符");
            }
            boolean enabled = rule.getEnabled() == null || Boolean.TRUE.equals(rule.getEnabled());
            compiled.add(compile(name, expression, enabled));
        }
        return compiled;
    }

    private CompiledRule compile(String ruleName, String expression, boolean enabled) {
        if (!StringUtils.hasText(expression)) {
            throw syntaxError(ruleName, 1, "表达式不能为空");
        }
        if (expression.length() > MAX_EXPRESSION_LENGTH) {
            throw syntaxError(ruleName, MAX_EXPRESSION_LENGTH + 1,
                    "表达式不能超过 " + MAX_EXPRESSION_LENGTH + " 个字符");
        }
        try {
            Parser parser = new Parser(expression);
            Expr expr = parser.parseExpression();
            parser.expectEnd();
            return new CompiledRule(ruleName, expression, enabled, expr);
        } catch (SyntaxException e) {
            throw syntaxError(ruleName, e.position, e.getMessage());
        }
    }

    private BusinessException syntaxError(String ruleName, int position, String reason) {
        return new BusinessException("过滤规则「" + ruleName + "」表达式错误：第 "
                + position + " 个字符处" + reason);
    }

    private boolean matches(CompiledRule rule, Map<String, Object> row) {
        EvalContext context = new EvalContext(row == null ? Map.of() : row);
        Object value = rule.expr.eval(context);
        if (context.unknownField) {
            // 字段不存在：整条规则不通过
            return false;
        }
        return truthy(value);
    }

    // ------------------------------------------------------------------
    // 求值上下文与结果转换
    // ------------------------------------------------------------------

    /** 编译后的规则：名称用于错误提示，enabled=false 不参与计算。 */
    private record CompiledRule(String name, String expression, boolean enabled, Expr expr) {
    }

    private static final class EvalContext {

        private final Map<String, Object> row;

        private final Map<String, String> lowerToKey = new HashMap<>();

        private boolean unknownField;

        private EvalContext(Map<String, Object> row) {
            this.row = row;
            for (String key : row.keySet()) {
                lowerToKey.putIfAbsent(key.toLowerCase(Locale.ROOT), key);
            }
        }

        private Object field(String name) {
            String key = lowerToKey.get(name.toLowerCase(Locale.ROOT));
            if (key == null) {
                unknownField = true;
                return null;
            }
            return row.get(key);
        }
    }

    private static boolean truthy(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        BigDecimal number = toNumber(value);
        if (number != null) {
            return number.signum() != 0;
        }
        if (value instanceof String text) {
            return !text.isEmpty();
        }
        return true;
    }

    /** 仅接受 Number 类型（JDBC 数值列天然为 Number），不做字符串隐式转换。 */
    private static BigDecimal toNumber(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return BigDecimal.valueOf(((Number) value).longValue());
        }
        if (value instanceof Double || value instanceof Float) {
            return BigDecimal.valueOf(((Number) value).doubleValue());
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        return null;
    }

    private static String asText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        return String.valueOf(value);
    }

    private static Boolean compare(String operator, Object left, Object right) {
        if (left == null || right == null) {
            // 空值比较一律不通过（isNull/notNull 单独处理）
            return Boolean.FALSE;
        }
        if (left instanceof Boolean || right instanceof Boolean) {
            if (!(left instanceof Boolean a) || !(right instanceof Boolean b)) {
                return Boolean.FALSE;
            }
            return switch (operator) {
                case "==" -> a.equals(b);
                case "!=" -> !a.equals(b);
                default -> Boolean.FALSE;
            };
        }
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        int cmp;
        if (leftNumber != null && rightNumber != null) {
            cmp = leftNumber.compareTo(rightNumber);
        } else if (left instanceof String a && right instanceof String b) {
            cmp = a.compareTo(b);
        } else {
            // 类型不一致时不做隐式转换，比较不通过
            return Boolean.FALSE;
        }
        return switch (operator) {
            case ">" -> cmp > 0;
            case ">=" -> cmp >= 0;
            case "<" -> cmp < 0;
            case "<=" -> cmp <= 0;
            case "==" -> cmp == 0;
            case "!=" -> cmp != 0;
            default -> Boolean.FALSE;
        };
    }

    private static Object arithmetic(String operator, Object left, Object right) {
        if (left == null || right == null) {
            return null;
        }
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        if ("+".equals(operator) && (leftNumber == null || rightNumber == null)) {
            return asText(left) + asText(right);
        }
        if (leftNumber == null || rightNumber == null) {
            return null;
        }
        try {
            return switch (operator) {
                case "+" -> leftNumber.add(rightNumber);
                case "-" -> leftNumber.subtract(rightNumber);
                case "*" -> leftNumber.multiply(rightNumber);
                case "/" -> rightNumber.signum() == 0
                        ? null
                        : leftNumber.divide(rightNumber, 10, RoundingMode.HALF_UP).stripTrailingZeros();
                case "%" -> rightNumber.signum() == 0 ? null : leftNumber.remainder(rightNumber);
                default -> null;
            };
        } catch (ArithmeticException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 函数
    // ------------------------------------------------------------------

    private static Object callFunction(String name, List<Object> args) {
        String fn = name.toLowerCase(Locale.ROOT);
        switch (fn) {
            case "contains" -> {
                return args.get(0) != null && args.get(1) != null
                        && asText(args.get(0)).contains(asText(args.get(1)));
            }
            case "startswith" -> {
                return args.get(0) != null && args.get(1) != null
                        && asText(args.get(0)).startsWith(asText(args.get(1)));
            }
            case "endswith" -> {
                return args.get(0) != null && args.get(1) != null
                        && asText(args.get(0)).endsWith(asText(args.get(1)));
            }
            case "like" -> {
                if (args.get(0) == null || args.get(1) == null) {
                    return Boolean.FALSE;
                }
                return likeMatch(asText(args.get(0)), asText(args.get(1)));
            }
            case "in" -> {
                Object target = args.get(0);
                if (target == null) {
                    return Boolean.FALSE;
                }
                for (int i = 1; i < args.size(); i++) {
                    if (valueEquals(target, args.get(i))) {
                        return Boolean.TRUE;
                    }
                }
                return Boolean.FALSE;
            }
            case "isnull" -> {
                return args.get(0) == null;
            }
            case "notnull" -> {
                return args.get(0) != null;
            }
            case "lower" -> {
                return args.get(0) == null ? null : asText(args.get(0)).toLowerCase(Locale.ROOT);
            }
            case "upper" -> {
                return args.get(0) == null ? null : asText(args.get(0)).toUpperCase(Locale.ROOT);
            }
            case "len" -> {
                return args.get(0) == null ? BigDecimal.ZERO : BigDecimal.valueOf(asText(args.get(0)).length());
            }
            case "abs" -> {
                BigDecimal number = toNumber(args.get(0));
                return number == null ? null : number.abs();
            }
            case "round" -> {
                BigDecimal number = toNumber(args.get(0));
                if (number == null) {
                    return null;
                }
                int digits = 0;
                if (args.size() > 1) {
                    BigDecimal rawDigits = toNumber(args.get(1));
                    if (rawDigits == null) {
                        return null;
                    }
                    digits = rawDigits.intValue();
                }
                return number.setScale(digits, RoundingMode.HALF_UP).stripTrailingZeros();
            }
            case "number" -> {
                Object value = args.get(0);
                if (value == null) {
                    return null;
                }
                BigDecimal number = toNumber(value);
                if (number != null) {
                    return number;
                }
                if (value instanceof String text) {
                    try {
                        return new BigDecimal(text.trim());
                    } catch (NumberFormatException e) {
                        return null;
                    }
                }
                return null;
            }
            case "string" -> {
                return args.get(0) == null ? null : asText(args.get(0));
            }
            default -> {
                return null;
            }
        }
    }

    private static boolean valueEquals(Object left, Object right) {
        if (left == null || right == null) {
            return false;
        }
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        if (leftNumber != null && rightNumber != null) {
            return leftNumber.compareTo(rightNumber) == 0;
        }
        return left.equals(right) || asText(left).equals(asText(right));
    }

    /** SQL LIKE：% 任意长度、_ 单字符；其余字符按字面量匹配。 */
    private static boolean likeMatch(String value, String pattern) {
        StringBuilder regex = new StringBuilder("^");
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '%') {
                regex.append(".*");
            } else if (c == '_') {
                regex.append('.');
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        regex.append('$');
        Matcher matcher = Pattern.compile(regex.toString(), Pattern.DOTALL).matcher(value);
        return matcher.matches();
    }

    // ------------------------------------------------------------------
    // 表达式 AST
    // ------------------------------------------------------------------

    @FunctionalInterface
    private interface Expr {
        Object eval(EvalContext context);
    }

    private record LiteralExpr(Object value) implements Expr {
        @Override
        public Object eval(EvalContext context) {
            return value;
        }
    }

    private record FieldExpr(String name) implements Expr {
        @Override
        public Object eval(EvalContext context) {
            return context.field(name);
        }
    }

    private record UnaryExpr(String operator, Expr operand) implements Expr {
        @Override
        public Object eval(EvalContext context) {
            Object value = operand.eval(context);
            return switch (operator) {
                case "!" -> !truthy(value);
                case "-" -> {
                    BigDecimal number = toNumber(value);
                    yield number == null ? null : number.negate();
                }
                default -> value;
            };
        }
    }

    private record BinaryExpr(String operator, Expr left, Expr right) implements Expr {
        @Override
        public Object eval(EvalContext context) {
            if ("&&".equals(operator)) {
                Object leftValue = left.eval(context);
                if (!truthy(leftValue)) {
                    return Boolean.FALSE;
                }
                return truthy(right.eval(context));
            }
            if ("||".equals(operator)) {
                Object leftValue = left.eval(context);
                if (truthy(leftValue)) {
                    return Boolean.TRUE;
                }
                return truthy(right.eval(context));
            }
            Object leftValue = left.eval(context);
            Object rightValue = right.eval(context);
            return switch (operator) {
                case ">", ">=", "<", "<=", "==", "!=" -> compare(operator, leftValue, rightValue);
                default -> arithmetic(operator, leftValue, rightValue);
            };
        }
    }

    private record FunctionExpr(String name, List<Expr> args) implements Expr {
        @Override
        public Object eval(EvalContext context) {
            List<Object> values = new ArrayList<>(args.size());
            for (Expr arg : args) {
                values.add(arg.eval(context));
            }
            return callFunction(name, values);
        }
    }

    // ------------------------------------------------------------------
    // 词法 + 语法解析（递归下降）
    // ------------------------------------------------------------------

    private enum TokenType {
        NUMBER, STRING, IDENT, OPERATOR, LPAREN, RPAREN, COMMA, EOF
    }

    private record Token(TokenType type, String text, int position) {
    }

    /** 解析期语法异常，position 为 1 起的字符位置。 */
    private static final class SyntaxException extends RuntimeException {

        private final int position;

        private SyntaxException(int position, String message) {
            super(message);
            this.position = position;
        }
    }

    private static final class Parser {

        private static final Map<String, Integer> MIN_ARGS = Map.ofEntries(
                Map.entry("contains", 2), Map.entry("startswith", 2), Map.entry("endswith", 2),
                Map.entry("like", 2), Map.entry("in", 2),
                Map.entry("isnull", 1), Map.entry("notnull", 1), Map.entry("lower", 1),
                Map.entry("upper", 1), Map.entry("len", 1), Map.entry("abs", 1),
                Map.entry("round", 1), Map.entry("number", 1), Map.entry("string", 1));

        private static final Map<String, Integer> MAX_ARGS = Map.of(
                "round", 2);

        private final String source;

        private final List<Token> tokens;

        private int index;

        private Parser(String source) {
            this.source = source;
            this.tokens = tokenize(source);
        }

        private Expr parseExpression() {
            return parseOr();
        }

        private void expectEnd() {
            Token token = peek();
            if (token.type != TokenType.EOF) {
                throw new SyntaxException(token.position, "存在多余的字符 '" + token.text + "'");
            }
        }

        private Expr parseOr() {
            Expr expr = parseAnd();
            while (matchOperator("||")) {
                expr = new BinaryExpr("||", expr, parseAnd());
            }
            return expr;
        }

        private Expr parseAnd() {
            Expr expr = parseEquality();
            while (matchOperator("&&")) {
                expr = new BinaryExpr("&&", expr, parseEquality());
            }
            return expr;
        }

        private Expr parseEquality() {
            Expr expr = parseComparison();
            while (true) {
                if (matchOperator("==")) {
                    expr = new BinaryExpr("==", expr, parseComparison());
                } else if (matchOperator("!=")) {
                    expr = new BinaryExpr("!=", expr, parseComparison());
                } else {
                    return expr;
                }
            }
        }

        private Expr parseComparison() {
            Expr expr = parseAdditive();
            while (true) {
                String operator = null;
                for (String candidate : List.of(">=", "<=", ">", "<")) {
                    if (checkOperator(candidate)) {
                        operator = candidate;
                        break;
                    }
                }
                if (operator == null) {
                    // 支持 SQL 风格的 x in (a, b, c)，与 in(x, a, b) 等价
                    if (matchInKeyword()) {
                        expr = parseIn(expr);
                        continue;
                    }
                    return expr;
                }
                advance();
                expr = new BinaryExpr(operator, expr, parseAdditive());
            }
        }

        private boolean matchInKeyword() {
            Token token = peek();
            if (token.type == TokenType.IDENT && "in".equalsIgnoreCase(token.text)) {
                advance();
                return true;
            }
            return false;
        }

        private Expr parseIn(Expr left) {
            List<Expr> args = new ArrayList<>();
            args.add(left);
            if (peek().type == TokenType.LPAREN) {
                advance();
                if (peek().type != TokenType.RPAREN) {
                    args.add(parseExpression());
                    while (peek().type == TokenType.COMMA) {
                        advance();
                        args.add(parseExpression());
                    }
                }
                Token closing = peek();
                if (closing.type != TokenType.RPAREN) {
                    throw new SyntaxException(closing.position, "缺少右括号");
                }
                advance();
            } else {
                args.add(parseAdditive());
            }
            if (args.size() < 2) {
                throw new SyntaxException(peek().position, "in 至少需要 2 个参数");
            }
            return new FunctionExpr("in", args);
        }

        private Expr parseAdditive() {
            Expr expr = parseMultiplicative();
            while (true) {
                if (matchOperator("+")) {
                    expr = new BinaryExpr("+", expr, parseMultiplicative());
                } else if (matchOperator("-")) {
                    expr = new BinaryExpr("-", expr, parseMultiplicative());
                } else {
                    return expr;
                }
            }
        }

        private Expr parseMultiplicative() {
            Expr expr = parseUnary();
            while (true) {
                if (matchOperator("*")) {
                    expr = new BinaryExpr("*", expr, parseUnary());
                } else if (matchOperator("/")) {
                    expr = new BinaryExpr("/", expr, parseUnary());
                } else if (matchOperator("%")) {
                    expr = new BinaryExpr("%", expr, parseUnary());
                } else {
                    return expr;
                }
            }
        }

        private Expr parseUnary() {
            if (matchOperator("!")) {
                return new UnaryExpr("!", parseUnary());
            }
            if (matchOperator("-")) {
                return new UnaryExpr("-", parseUnary());
            }
            if (matchOperator("+")) {
                return parseUnary();
            }
            return parsePrimary();
        }

        private Expr parsePrimary() {
            Token token = peek();
            switch (token.type) {
                case NUMBER -> {
                    advance();
                    try {
                        return new LiteralExpr(new BigDecimal(token.text));
                    } catch (NumberFormatException e) {
                        throw new SyntaxException(token.position, "数字格式不正确 '" + token.text + "'");
                    }
                }
                case STRING -> {
                    advance();
                    return new LiteralExpr(token.text);
                }
                case IDENT -> {
                    advance();
                    String lowered = token.text.toLowerCase(Locale.ROOT);
                    if ("true".equals(lowered)) {
                        return new LiteralExpr(Boolean.TRUE);
                    }
                    if ("false".equals(lowered)) {
                        return new LiteralExpr(Boolean.FALSE);
                    }
                    if ("null".equals(lowered)) {
                        return new LiteralExpr(null);
                    }
                    if (peek().type == TokenType.LPAREN && token.position + token.text.length() == peek().position) {
                        return parseFunction(token);
                    }
                    return new FieldExpr(token.text);
                }
                case LPAREN -> {
                    advance();
                    Expr expr = parseExpression();
                    Token closing = peek();
                    if (closing.type != TokenType.RPAREN) {
                        throw new SyntaxException(closing.position, "缺少右括号");
                    }
                    advance();
                    return expr;
                }
                case EOF -> throw new SyntaxException(token.position, "表达式不完整，缺少操作数");
                default -> throw new SyntaxException(token.position, "意外的符号 '" + token.text + "'");
            }
        }

        private Expr parseFunction(Token nameToken) {
            String name = nameToken.text.toLowerCase(Locale.ROOT);
            Integer minArgs = MIN_ARGS.get(name);
            if (minArgs == null) {
                throw new SyntaxException(nameToken.position, "未知函数 '" + nameToken.text + "'");
            }
            advance(); // 跳过 '('
            List<Expr> args = new ArrayList<>();
            if (peek().type != TokenType.RPAREN) {
                args.add(parseExpression());
                while (peek().type == TokenType.COMMA) {
                    advance();
                    args.add(parseExpression());
                }
            }
            Token closing = peek();
            if (closing.type != TokenType.RPAREN) {
                throw new SyntaxException(closing.position, "缺少右括号");
            }
            advance();
            int maxArgs = MAX_ARGS.getOrDefault(name, minArgs);
            if (args.size() < minArgs) {
                throw new SyntaxException(nameToken.position,
                        "函数 " + nameToken.text + " 至少需要 " + minArgs + " 个参数");
            }
            if (args.size() > maxArgs) {
                throw new SyntaxException(nameToken.position,
                        "函数 " + nameToken.text + " 最多接受 " + maxArgs + " 个参数");
            }
            return new FunctionExpr(name, args);
        }

        private Token peek() {
            return tokens.get(index);
        }

        private void advance() {
            if (index < tokens.size() - 1) {
                index++;
            }
        }

        private boolean matchOperator(String operator) {
            if (checkOperator(operator)) {
                advance();
                return true;
            }
            return false;
        }

        private boolean checkOperator(String operator) {
            Token token = peek();
            return token.type == TokenType.OPERATOR && token.text.equals(operator);
        }

        private static List<Token> tokenize(String source) {
            List<Token> tokens = new ArrayList<>();
            int index = 0;
            int length = source.length();
            while (index < length) {
                char c = source.charAt(index);
                if (Character.isWhitespace(c)) {
                    index++;
                    continue;
                }
                int start = index;
                int position = start + 1;
                if (Character.isDigit(c) || (c == '.' && index + 1 < length
                        && Character.isDigit(source.charAt(index + 1)))) {
                    index++;
                    while (index < length && Character.isDigit(source.charAt(index))) {
                        index++;
                    }
                    if (index < length && source.charAt(index) == '.') {
                        index++;
                        while (index < length && Character.isDigit(source.charAt(index))) {
                            index++;
                        }
                    }
                    tokens.add(new Token(TokenType.NUMBER, source.substring(start, index), position));
                    continue;
                }
                if (c == '\'' || c == '"') {
                    index++;
                    StringBuilder value = new StringBuilder();
                    boolean closed = false;
                    while (index < length) {
                        char ch = source.charAt(index);
                        if (ch == '\\' && index + 1 < length) {
                            char escaped = source.charAt(index + 1);
                            value.append(switch (escaped) {
                                case 'n' -> '\n';
                                case 't' -> '\t';
                                case 'r' -> '\r';
                                default -> escaped;
                            });
                            index += 2;
                            continue;
                        }
                        if (ch == c) {
                            index++;
                            closed = true;
                            break;
                        }
                        value.append(ch);
                        index++;
                    }
                    if (!closed) {
                        throw new SyntaxException(position, "字符串缺少结束引号");
                    }
                    tokens.add(new Token(TokenType.STRING, value.toString(), position));
                    continue;
                }
                if (Character.isLetter(c) || c == '_') {
                    index++;
                    while (index < length
                            && (Character.isLetterOrDigit(source.charAt(index)) || source.charAt(index) == '_')) {
                        index++;
                    }
                    tokens.add(new Token(TokenType.IDENT, source.substring(start, index), position));
                    continue;
                }
                if (index + 1 < length) {
                    String two = source.substring(index, index + 2);
                    if (List.of(">=", "<=", "==", "!=", "&&", "||").contains(two)) {
                        tokens.add(new Token(TokenType.OPERATOR, two, position));
                        index += 2;
                        continue;
                    }
                }
                if ("+-*/%><!".indexOf(c) >= 0) {
                    tokens.add(new Token(TokenType.OPERATOR, String.valueOf(c), position));
                    index++;
                    continue;
                }
                if (c == '(') {
                    tokens.add(new Token(TokenType.LPAREN, "(", position));
                    index++;
                    continue;
                }
                if (c == ')') {
                    tokens.add(new Token(TokenType.RPAREN, ")", position));
                    index++;
                    continue;
                }
                if (c == ',') {
                    tokens.add(new Token(TokenType.COMMA, ",", position));
                    index++;
                    continue;
                }
                throw new SyntaxException(position, "无法识别的字符 '" + c + "'");
            }
            tokens.add(new Token(TokenType.EOF, "", length + 1));
            return tokens;
        }
    }
}
