package com.lowcode.viz.module.page.snapshot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.common.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SnapshotCodec 契约测试：固定 v1 样本的幂等读写、版本缺省/未知处理、组件字段容错。
 */
class SnapshotCodecTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final SnapshotCodec codec = new SnapshotCodec(objectMapper);

    @Test
    @DisplayName("读取 v1 样本 -> 写回 -> 再读，结构与关键字段幂等")
    void readWriteRead_isIdempotent() throws Exception {
        JsonNode sample = readSample();

        PageSnapshot first = codec.read(sample);
        assertThat(first.schemaVersion()).isEqualTo(SnapshotCodec.LATEST_SCHEMA_VERSION);
        assertThat(first.page().name()).isEqualTo("销售大屏");
        assertThat(first.page().canvas().path("width").asInt()).isEqualTo(1920);
        assertThat(first.components()).hasSize(2);

        ObjectNode written = codec.write(first);
        assertThat(written.path("schemaVersion").asInt()).isEqualTo(SnapshotCodec.LATEST_SCHEMA_VERSION);
        assertThat(written.path("page").path("name").asText()).isEqualTo("销售大屏");

        PageSnapshot second = codec.read(written);
        assertThat(second.page().name()).isEqualTo(first.page().name());
        assertThat(second.page().description()).isEqualTo(first.page().description());
        assertThat(second.page().canvas()).isEqualTo(first.page().canvas());
        assertThat(second.components()).hasSize(first.components().size());
        assertThat(second.components().get(0).uid()).isEqualTo("c-1");
        assertThat(second.components().get(0).compType()).isEqualTo("BAR");
        assertThat(second.components().get(0).props().path("title").asText()).isEqualTo("销售额");
        assertThat(second.components().get(0).data().path("datasetId").asLong()).isEqualTo(12L);
        assertThat(second.components().get(1).data()).isNull();
    }

    @Test
    @DisplayName("缺少 schemaVersion 时按 v1 处理")
    void missingSchemaVersion_defaultsToV1() throws Exception {
        JsonNode sample = readSample();
        ((ObjectNode) sample).remove("schemaVersion");

        PageSnapshot snapshot = codec.read(sample);

        assertThat(snapshot.schemaVersion()).isEqualTo(1);
        assertThat(snapshot.components()).hasSize(2);
    }

    @Test
    @DisplayName("未知 schemaVersion 返回 400")
    void unknownSchemaVersion_rejected() throws Exception {
        JsonNode sample = readSample();
        ((ObjectNode) sample).put("schemaVersion", 99);

        assertThatThrownBy(() -> codec.read(sample))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不支持的快照版本：99");
    }

    @Test
    @DisplayName("组件缺 props/data 时容错为 {} / null，不抛异常")
    void missingPropsAndData_areTolerated() throws Exception {
        JsonNode json = objectMapper.readTree("""
                {"schemaVersion":1,"page":{"name":"空数据页","canvas":{"width":800,"height":600}},
                 "components":[{"uid":"c-1","compType":"TEXT","x":0,"y":0,"w":100,"h":40}]}
                """);

        PageSnapshot snapshot = codec.read(json);

        assertThat(snapshot.components()).hasSize(1);
        ComponentData component = snapshot.components().get(0);
        assertThat(component.props()).isNotNull();
        assertThat(component.props().isObject()).isTrue();
        assertThat(component.props().isEmpty()).isTrue();
        assertThat(component.data()).isNull();
        assertThat(component.zIndex()).isZero();
    }

    private JsonNode readSample() throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("snapshot/v1-page.json")) {
            assertThat(in).as("快照样本 snapshot/v1-page.json 应存在").isNotNull();
            return objectMapper.readTree(in);
        }
    }
}
