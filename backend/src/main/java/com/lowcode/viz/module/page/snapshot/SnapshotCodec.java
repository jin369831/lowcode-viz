package com.lowcode.viz.module.page.snapshot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lowcode.viz.common.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 页面快照编解码器：只做「结构互转 + 版本迁移」，不含任何业务策略。
 * <p>发布版本、模板保存、模板实例化共用本类；调用方拿到 {@link PageSnapshot} 后再做数据集重绑定、
 * 使用次数累加等后处理。这里不出现 pageId / versionNo / templateId / rebind 等业务概念。</p>
 * <p>协议演进：{@link #read} 按 schemaVersion 解析，未知版本直接 400；{@link #write} 永远输出最新版本；
 * 新增版本时在 {@link #migrate} 中补转换分支。</p>
 */
@Component
@RequiredArgsConstructor
public class SnapshotCodec {

    /** 当前最新的快照协议版本 */
    public static final int LATEST_SCHEMA_VERSION = 1;

    private static final int DEFAULT_CANVAS_WIDTH = 1920;

    private static final int DEFAULT_CANVAS_HEIGHT = 1080;

    private final ObjectMapper objectMapper;

    /**
     * 读取快照。null / 空对象按空快照处理（默认画布 1920×1080）；
     * 缺少 schemaVersion 时按 v1 兼容；未知版本抛 400「不支持的快照版本：X」。
     */
    public PageSnapshot read(JsonNode json) {
        if (json == null || json.isNull() || !json.isObject() || json.isEmpty()) {
            return emptySnapshot();
        }

        int schemaVersion = json.hasNonNull("schemaVersion") ? json.get("schemaVersion").asInt(0) : 1;
        if (schemaVersion != LATEST_SCHEMA_VERSION) {
            throw new BusinessException("不支持的快照版本：" + schemaVersion);
        }

        JsonNode pageNode = json.get("page");
        PageMeta page = new PageMeta(
                textOrNull(pageNode, "name"),
                textOrNull(pageNode, "description"),
                canvasOrNull(pageNode));

        List<ComponentData> components = new ArrayList<>();
        JsonNode componentsNode = json.get("components");
        if (componentsNode != null && componentsNode.isArray()) {
            for (JsonNode node : componentsNode) {
                if (node != null && node.isObject()) {
                    components.add(readComponent(node));
                }
            }
        }
        return new PageSnapshot(schemaVersion, page, components);
    }

    /** 写出快照：始终使用最新 schemaVersion，page 缺省时补默认画布。 */
    public ObjectNode write(PageSnapshot snapshot) {
        PageSnapshot source = snapshot == null ? emptySnapshot() : snapshot;
        PageMeta page = source.page();

        ObjectNode root = objectMapper.createObjectNode();
        root.put("schemaVersion", LATEST_SCHEMA_VERSION);

        ObjectNode pageNode = root.putObject("page");
        putTextOrNull(pageNode, "name", page == null ? null : page.name());
        putTextOrNull(pageNode, "description", page == null ? null : page.description());
        pageNode.set("canvas", page == null || page.canvas() == null ? defaultCanvas() : page.canvas());

        ArrayNode componentsNode = root.putArray("components");
        for (ComponentData component : source.components()) {
            if (component == null) {
                continue;
            }
            ObjectNode node = componentsNode.addObject();
            node.put("uid", component.uid());
            node.put("compType", component.compType());
            putTextOrNull(node, "name", component.name());
            node.put("x", component.x());
            node.put("y", component.y());
            node.put("w", component.w());
            node.put("h", component.h());
            node.put("zIndex", component.zIndex());
            node.set("props", component.props() == null ? objectMapper.createObjectNode() : component.props());
            if (component.data() == null) {
                node.putNull("data");
            } else {
                node.set("data", component.data());
            }
        }
        return root;
    }

    /**
     * 版本迁移：读旧版本、写新版本。当前只有 v1，后续新增版本时在这里按 schemaVersion 分支转换。
     */
    public PageSnapshot migrate(JsonNode json) {
        PageSnapshot snapshot = read(json);
        return new PageSnapshot(LATEST_SCHEMA_VERSION, snapshot.page(), snapshot.components());
    }

    /** 空快照：默认画布，无组件 */
    public PageSnapshot emptySnapshot() {
        return new PageSnapshot(LATEST_SCHEMA_VERSION,
                new PageMeta(null, null, defaultCanvas()),
                List.of());
    }

    private ComponentData readComponent(JsonNode node) {
        JsonNode props = node.get("props");
        if (props == null || props.isNull()) {
            props = objectMapper.createObjectNode();
        }
        JsonNode data = node.get("data");
        if (data != null && data.isNull()) {
            data = null;
        }
        return new ComponentData(
                node.path("uid").asText(""),
                node.path("compType").asText(""),
                textOrNull(node, "name"),
                node.path("x").asInt(0),
                node.path("y").asInt(0),
                node.path("w").asInt(0),
                node.path("h").asInt(0),
                node.path("zIndex").asInt(0),
                props,
                data);
    }

    private JsonNode canvasOrNull(JsonNode pageNode) {
        if (pageNode == null || !pageNode.isObject()) {
            return defaultCanvas();
        }
        JsonNode canvas = pageNode.get("canvas");
        return canvas == null || canvas.isNull() ? defaultCanvas() : canvas;
    }

    private ObjectNode defaultCanvas() {
        ObjectNode canvas = objectMapper.createObjectNode();
        canvas.put("width", DEFAULT_CANVAS_WIDTH);
        canvas.put("height", DEFAULT_CANVAS_HEIGHT);
        return canvas;
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return null;
        }
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static void putTextOrNull(ObjectNode node, String field, String value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }
}
