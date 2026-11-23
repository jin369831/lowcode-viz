package com.lowcode.viz.module.dataset.service;

import com.lowcode.viz.common.BusinessException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SQL 安全校验器：数据集只允许只读的单条 SELECT / WITH 查询。
 *
 * <p>校验步骤（对应接口约定 §3）：</p>
 * <ol>
 *     <li>移除字符串字面量与注释（替换为空格，保留长度），避免字符串内的关键字误杀；</li>
 *     <li>第一条关键字必须是 SELECT 或 WITH；</li>
 *     <li>分号后若仍有非空白内容，视为多语句，直接拒绝；</li>
 *     <li>按词边界拦截 INSERT/UPDATE/DELETE/DROP/ALTER/CREATE 等 DML/DDL 与危险函数；</li>
 *     <li>解析 <code>:name</code> 参数，并生成可执行的 <code>?</code> 占位 SQL。</li>
 * </ol>
 *
 * <p>说明：MySQL 的 <code>/*! ... *&#47;</code> 可执行注释会绕过“去注释”检查，
 * 因此这里额外直接拒绝该语法。</p>
 */
@Component
public class SqlSafetyValidator {

    /** 校验结果：可执行 SQL（:name 已替换为 ?）与参数名顺序 */
    public record CheckResult(String executableSql, List<String> paramNames) {
    }

    private static final Pattern FIRST_KEYWORD =
            Pattern.compile("^\\s*(select|with)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern FORBIDDEN_KEYWORD = Pattern.compile(
            "\\b(insert|update|delete|drop|alter|create|truncate|grant|revoke|merge|call|exec|execute"
                    + "|load_file|load\\s+data|sleep|benchmark)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern FORBIDDEN_FILE = Pattern.compile(
            "\\binto\\s+(outfile|dumpfile)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern PARAM_NAME =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /**
     * 校验 SQL 并返回可执行 SQL 与参数名列表。
     *
     * @throws BusinessException 校验不通过（HTTP 400）
     */
    public CheckResult validate(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new BusinessException("SQL 不能为空");
        }

        // 1. 去除字符串与注释，code[i] 标记第 i 个字符是否属于可执行代码
        boolean[] code = maskStringsAndComments(sql);
        StringBuilder codeBuffer = new StringBuilder(sql.length());
        for (int i = 0; i < sql.length(); i++) {
            codeBuffer.append(code[i] ? sql.charAt(i) : ' ');
        }
        String codeText = codeBuffer.toString();
        String codeTrimmed = codeText.trim();
        if (codeTrimmed.isEmpty()) {
            throw new BusinessException("SQL 不能为空");
        }

        // 2. 必须是单条 SELECT / WITH
        if (!FIRST_KEYWORD.matcher(codeTrimmed).find()) {
            throw new BusinessException("SQL 校验失败：仅允许单条 SELECT 或 WITH 查询");
        }

        // 3. 分号后仍有内容 = 多语句
        int semicolon = codeText.indexOf(';');
        if (semicolon >= 0 && !codeText.substring(semicolon + 1).isBlank()) {
            throw new BusinessException("SQL 校验失败：仅允许单条 SQL 语句");
        }

        // 4. 危险关键字（按词边界，大小写不敏感）
        Matcher forbidden = FORBIDDEN_KEYWORD.matcher(codeText);
        if (forbidden.find()) {
            throw new BusinessException("SQL 校验失败：不允许的关键字 " + forbidden.group().toLowerCase(Locale.ROOT));
        }
        if (FORBIDDEN_FILE.matcher(codeText).find()) {
            throw new BusinessException("SQL 校验失败：不允许的关键字 into outfile / into dumpfile");
        }
        // MySQL 可执行注释（/*! ... */）会被数据库执行，但上面的掩码已把它当作注释抹掉，
        // 因此必须对原始 SQL 做检查，否则注释内的危险语句会绕过校验。
        if (sql.contains("/*!")) {
            throw new BusinessException("SQL 校验失败：不允许使用 MySQL 可执行注释");
        }

        // 5. :name → ?，只替换字符串/注释之外的部分
        StringBuilder executable = new StringBuilder(sql.length());
        Set<String> paramNames = new LinkedHashSet<>();
        int i = 0;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (code[i] && c == ':') {
                Matcher matcher = PARAM_NAME.matcher(sql.substring(i + 1));
                if (matcher.lookingAt()) {
                    paramNames.add(matcher.group());
                    executable.append('?');
                    i += 1 + matcher.group().length();
                    continue;
                }
            }
            executable.append(c);
            i++;
        }

        return new CheckResult(executable.toString(), new ArrayList<>(paramNames));
    }

    /**
     * 标记可执行代码位置：字符串字面量与注释内的字符标记为 false。
     * <p>支持单引号字符串、双引号/反引号标识符、-- 行注释、# 行注释、块注释。</p>
     */
    private boolean[] maskStringsAndComments(String sql) {
        boolean[] code = new boolean[sql.length()];
        int i = 0;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                int end = skipQuoted(sql, i, c);
                i = end;
                continue;
            }
            if (c == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                i = skipLineComment(sql, i);
                continue;
            }
            if (c == '#') {
                i = skipLineComment(sql, i);
                continue;
            }
            if (c == '/' && i + 1 < sql.length() && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? sql.length() : end + 2;
                continue;
            }
            code[i] = true;
            i++;
        }
        return code;
    }

    /** 跳过引号内的内容（支持反斜杠转义与双写转义），返回引号后的下标 */
    private int skipQuoted(String sql, int start, char quote) {
        int i = start + 1;
        while (i < sql.length()) {
            char c = sql.charAt(i);
            if (c == '\\' && quote == '\'' && i + 1 < sql.length()) {
                i += 2;
                continue;
            }
            if (c == quote) {
                if (i + 1 < sql.length() && sql.charAt(i + 1) == quote) {
                    i += 2;
                    continue;
                }
                return i + 1;
            }
            i++;
        }
        // 未闭合的字符串：吞掉剩余内容（随后会被其他规则拒绝或被数据库报错）
        return sql.length();
    }

    /** 跳过行注释，返回换行后的下标 */
    private int skipLineComment(String sql, int start) {
        int end = sql.indexOf('\n', start);
        return end < 0 ? sql.length() : end + 1;
    }
}
