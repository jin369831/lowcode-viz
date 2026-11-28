package com.lowcode.viz.module.dataset.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.dataset.dto.FilterRuleRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 过滤规则表达式引擎单元测试：语法、优先级、函数、空值与错误位置提示。
 */
class DatasetFilterEvaluatorTest {

    private final DatasetFilterEvaluator evaluator = new DatasetFilterEvaluator(new ObjectMapper());

    @Test
    @DisplayName("数字比较与逻辑运算")
    void numericComparisonAndLogic() {
        Map<String, Object> row = row("AMOUNT", 120, "REGION", "华东");
        assertThat(evaluator.evaluate("AMOUNT > 100", row)).isTrue();
        assertThat(evaluator.evaluate("AMOUNT >= 120 && AMOUNT <= 120", row)).isTrue();
        assertThat(evaluator.evaluate("AMOUNT < 100 || REGION == '华东'", row)).isTrue();
        assertThat(evaluator.evaluate("!(AMOUNT > 100)", row)).isFalse();
    }

    @Test
    @DisplayName("算术优先级：先乘除后加减")
    void arithmeticPrecedence() {
        Map<String, Object> row = row("AMOUNT", 50);
        // 50 + 10 * 2 == 70
        assertThat(evaluator.evaluate("AMOUNT + 10 * 2 == 70", row)).isTrue();
        assertThat(evaluator.evaluate("(AMOUNT + 10) * 2 == 120", row)).isTrue();
        assertThat(evaluator.evaluate("AMOUNT % 7 == 1", row)).isTrue();
        assertThat(evaluator.evaluate("AMOUNT / 4 == 12.5", row)).isTrue();
    }

    @Test
    @DisplayName("字段名不区分大小写")
    void fieldNameIsCaseInsensitive() {
        Map<String, Object> row = row("Amount", 120);
        assertThat(evaluator.evaluate("AMOUNT > 100", row)).isTrue();
        assertThat(evaluator.evaluate("amount > 100", row)).isTrue();
    }

    @Test
    @DisplayName("字段不存在时规则不通过且不抛异常")
    void unknownFieldFailsRule() {
        Map<String, Object> row = row("AMOUNT", 120);
        assertThat(evaluator.evaluate("NOT_EXISTS > 1", row)).isFalse();
        assertThat(evaluator.evaluate("isNull(NOT_EXISTS)", row)).isFalse();
    }

    @Test
    @DisplayName("空值比较一律不通过，isNull/notNull 单独生效")
    void nullComparison() {
        Map<String, Object> row = row("AMOUNT", null, "REGION", "华东");
        assertThat(evaluator.evaluate("AMOUNT > 100", row)).isFalse();
        assertThat(evaluator.evaluate("AMOUNT == null", row)).isFalse();
        assertThat(evaluator.evaluate("isNull(AMOUNT)", row)).isTrue();
        assertThat(evaluator.evaluate("notNull(AMOUNT)", row)).isFalse();
        assertThat(evaluator.evaluate("notNull(REGION)", row)).isTrue();
    }

    @Test
    @DisplayName("字符串函数 contains / startsWith / endsWith / like")
    void stringFunctions() {
        Map<String, Object> row = row("NAME", "华东销售中心");
        assertThat(evaluator.evaluate("contains(NAME, '销售')", row)).isTrue();
        assertThat(evaluator.evaluate("startsWith(NAME, '华东')", row)).isTrue();
        assertThat(evaluator.evaluate("endsWith(NAME, '中心')", row)).isTrue();
        assertThat(evaluator.evaluate("like(NAME, '华东%中心')", row)).isTrue();
        assertThat(evaluator.evaluate("like(NAME, '华南%')", row)).isFalse();
    }

    @Test
    @DisplayName("in 函数匹配数字与字符串")
    void inFunction() {
        Map<String, Object> row = row("REGION", "华东", "LEVEL", 2);
        assertThat(evaluator.evaluate("REGION in ('华东', '华南')", row)).isTrue();
        assertThat(evaluator.evaluate("LEVEL in (1, 2, 3)", row)).isTrue();
        assertThat(evaluator.evaluate("LEVEL in (4, 5)", row)).isFalse();
    }

    @Test
    @DisplayName("lower / upper / len 函数")
    void textFunctions() {
        Map<String, Object> row = row("NAME", "AbC");
        assertThat(evaluator.evaluate("lower(NAME) == 'abc'", row)).isTrue();
        assertThat(evaluator.evaluate("upper(NAME) == 'ABC'", row)).isTrue();
        assertThat(evaluator.evaluate("len(NAME) == 3", row)).isTrue();
    }

    @Test
    @DisplayName("abs / round / number / string 函数")
    void numericFunctions() {
        Map<String, Object> row = row("DELTA", -12.345, "TEXT", "42");
        assertThat(evaluator.evaluate("abs(DELTA) == 12.345", row)).isTrue();
        assertThat(evaluator.evaluate("round(DELTA, 1) == -12.3", row)).isTrue();
        assertThat(evaluator.evaluate("number(TEXT) == 42", row)).isTrue();
        assertThat(evaluator.evaluate("string(42) == '42'", row)).isTrue();
    }

    @Test
    @DisplayName("字符串拼接与布尔字面量")
    void stringConcatAndBooleanLiteral() {
        Map<String, Object> row = row("A", "华东", "B", "区");
        assertThat(evaluator.evaluate("A + B == '华东区'", row)).isTrue();
        assertThat(evaluator.evaluate("true && !false", row)).isTrue();
    }

    @Test
    @DisplayName("除以零返回 null，比较不通过")
    void divisionByZero() {
        Map<String, Object> row = row("AMOUNT", 10);
        assertThat(evaluator.evaluate("AMOUNT / 0 > 1", row)).isFalse();
        assertThat(evaluator.evaluate("AMOUNT % 0 > 1", row)).isFalse();
    }

    @Test
    @DisplayName("字符串与数字不隐式互相比较")
    void noImplicitTypeCoercion() {
        Map<String, Object> row = row("AMOUNT", "120");
        assertThat(evaluator.evaluate("AMOUNT > 100", row)).isFalse();
        assertThat(evaluator.evaluate("AMOUNT == '120'", row)).isTrue();
    }

    @Test
    @DisplayName("多规则 AND 生效，enabled=false 的规则被忽略")
    void multipleRulesAndDisabled() {
        List<Map<String, Object>> rows = List.of(
                row("AMOUNT", 120, "REGION", "华东"),
                row("AMOUNT", 120, "REGION", "华南"),
                row("AMOUNT", 90, "REGION", "华东"));
        List<FilterRuleRequest> rules = List.of(
                rule("金额大于100", "AMOUNT > 100", true),
                rule("区域华东", "REGION == '华东'", false));
        List<Map<String, Object>> filtered = evaluator.filter(rules, rows);
        assertThat(filtered).hasSize(2);
    }

    @Test
    @DisplayName("表达式语法错误的消息包含规则名与字符位置")
    void syntaxErrorMessageContainsPosition() {
        // contains(NAME, 'x' 共 18 个字符，缺少右括号在第 19 个字符处
        assertThatThrownBy(() -> evaluator.evaluate("名称校验", "contains(NAME, 'x'", row()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("过滤规则「名称校验」表达式错误：第 19 个字符处缺少右括号");
    }

    @Test
    @DisplayName("未知函数与缺少操作数给出明确提示")
    void invalidFunctionAndIncompleteExpression() {
        assertThatThrownBy(() -> evaluator.evaluate("规则A", "sum(AMOUNT)", row()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未知函数 'sum'");
        assertThatThrownBy(() -> evaluator.evaluate("规则B", "AMOUNT >", row()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("表达式不完整，缺少操作数");
    }

    @Test
    @DisplayName("空表达式与超出长度的表达式被拒绝")
    void emptyAndTooLongExpression() {
        assertThatThrownBy(() -> evaluator.validateRules(List.of(rule("空规则", "   ", true))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("表达式不能为空");
        String longExpression = "AMOUNT > 0 && ".repeat(40) + "NAME == 'x'";
        assertThatThrownBy(() -> evaluator.validateRules(List.of(rule("过长", longExpression, true))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("表达式不能超过 500 个字符");
    }

    @Test
    @DisplayName("规则数量超过 10 条被拒绝")
    void tooManyRules() {
        List<FilterRuleRequest> rules = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            rules.add(rule("规则" + i, "AMOUNT > 0", true));
        }
        assertThatThrownBy(() -> evaluator.validateRules(rules))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("过滤规则最多 10 条");
    }

    @Test
    @DisplayName("合法规则校验通过，规则名缺省为未命名规则")
    void validateAcceptsValidRules() {
        evaluator.validateRules(List.of(
                rule("金额大于100", "AMOUNT > 100", true),
                rule(null, "isNull(REGION) || contains(NAME, '华东')", null)));
        assertThatThrownBy(() -> evaluator.evaluate("未命名规则", "AMOUNT >", row()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("过滤规则「未命名规则」");
    }

    @Test
    @DisplayName("规则 JSON 序列化后可反序列化，空规则返回空集合")
    void ruleJsonRoundTrip() {
        String json = evaluator.writeRules(List.of(rule("金额大于100", "AMOUNT > 100", true)));
        assertThat(json).contains("金额大于100").contains("AMOUNT > 100");
        assertThat(evaluator.readRules(json)).hasSize(1);
        assertThat(evaluator.readRules(null)).isEmpty();
        assertThat(evaluator.writeRules(List.of())).isNull();
    }

    // ------------------------------------------------------------------

    private FilterRuleRequest rule(String name, String expression, Boolean enabled) {
        FilterRuleRequest rule = new FilterRuleRequest();
        rule.setName(name);
        rule.setExpression(expression);
        rule.setEnabled(enabled);
        return rule;
    }

    private Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }

    @SuppressWarnings("unused")
    private Map<String, Object> emptyRow() {
        return new HashMap<>();
    }
}
