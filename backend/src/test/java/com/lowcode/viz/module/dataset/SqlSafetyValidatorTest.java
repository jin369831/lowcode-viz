package com.lowcode.viz.module.dataset;

import com.lowcode.viz.common.BusinessException;
import com.lowcode.viz.module.dataset.service.SqlSafetyValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SQL 安全校验单元测试：只允许单条 SELECT / WITH，并正确提取参数。
 */
class SqlSafetyValidatorTest {

    private final SqlSafetyValidator validator = new SqlSafetyValidator();

    @Test
    @DisplayName("普通 SELECT 与 WITH 查询通过校验")
    void acceptsSelectAndWith() {
        assertThat(validator.validate("select id, name from sys_user").paramNames()).isEmpty();
        assertThat(validator.validate("WITH t AS (SELECT 1 AS a) SELECT a FROM t").executableSql())
                .startsWith("WITH");
        assertThatCode(() -> validator.validate("select 1;")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("字符串字面量中的关键字不会被误判")
    void ignoresKeywordsInsideStringLiteral() {
        assertThatCode(() -> validator.validate(
                "select 'update; drop table x' as note, \"delete\" from sys_user where nickname = 'a''b'"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("非查询语句被拒绝")
    void rejectsNonSelectStatements() {
        assertThatThrownBy(() -> validator.validate("delete from sys_user"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅允许单条 SELECT 或 WITH");
        assertThatThrownBy(() -> validator.validate("update sys_user set nickname = 'x'"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅允许单条 SELECT 或 WITH");
        assertThatThrownBy(() -> validator.validate("insert into sys_user(username) values ('x')"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅允许单条 SELECT 或 WITH");
    }

    @Test
    @DisplayName("多语句与注释绕过被拒绝")
    void rejectsMultipleStatements() {
        assertThatThrownBy(() -> validator.validate("select 1; drop table sys_user"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅允许单条 SQL 语句");

        // 行注释换行后再写第二条语句
        assertThatThrownBy(() -> validator.validate("select 1; -- comment\n drop table sys_user"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅允许单条 SQL 语句");

        // 块注释隐藏第二条语句
        assertThatThrownBy(() -> validator.validate("select /* x */ 1; delete from sys_user"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅允许单条 SQL 语句");
    }

    @Test
    @DisplayName("子查询中的危险关键字被拒绝")
    void rejectsForbiddenKeywords() {
        assertThatThrownBy(() -> validator.validate("select * from t where 1 = (select sleep(1))"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("sleep");

        assertThatThrownBy(() -> validator.validate("select * from t into outfile '/tmp/a'"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("into outfile");

        assertThatThrownBy(() -> validator.validate("select 1 /*!; drop table t */"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("可执行注释");
    }

    @Test
    @DisplayName(":name 参数被替换为 ? 并按出现顺序提取")
    void extractsNamedParameters() {
        SqlSafetyValidator.CheckResult result = validator.validate(
                "select * from t where created_at >= :start and id >= :minId and name like :keyword");
        assertThat(result.executableSql())
                .isEqualTo("select * from t where created_at >= ? and id >= ? and name like ?");
        assertThat(result.paramNames()).containsExactly("start", "minId", "keyword");
    }

    @Test
    @DisplayName("空 SQL 被拒绝")
    void rejectsBlankSql() {
        assertThatThrownBy(() -> validator.validate("   "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("SQL 不能为空");
    }
}
