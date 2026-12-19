package devflow;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** 智谱 GLM Chat API 客户端（OpenAI 兼容格式，JDK 自带 HttpClient，无第三方 HTTP 依赖） */
public class LlmClient {

    private static final String API_URL = "https://open.bigmodel.cn/api/paas/v4/chat/completions";
    private static final String MODEL = "glm-4-flash";

    private final String apiKey;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public LlmClient(String apiKey) {
        this.apiKey = apiKey;
    }

    /**
     * 发起一次对话请求，返回模型回复文本。
     * @param systemPrompt 系统提示词（定义 Agent 角色与规则）
     * @param userPrompt   用户输入（需求描述 / 源代码等）
     */
    public String chat(String systemPrompt, String userPrompt) {
        JsonObject body = new JsonObject();
        body.addProperty("model", MODEL);
        body.addProperty("temperature", 0.3);

        JsonArray messages = new JsonArray();
        messages.add(message("system", systemPrompt));
        messages.add(message("user", userPrompt));
        body.add("messages", messages);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        try {
            HttpResponse<String> resp = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new RuntimeException("API 返回状态码 " + resp.statusCode() + "：" + resp.body());
            }
            JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
            return root.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString();
        } catch (java.io.IOException | java.lang.InterruptedException e) {
            throw new RuntimeException("调用 GLM API 失败：" + e.getMessage(), e);
        }
    }

    private static JsonObject message(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }
}
