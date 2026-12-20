package devflow;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Executors;

/**
 * serve 命令实现：Web 界面壳。
 * 基于 JDK 内置 com.sun.net.httpserver，零第三方 Web 依赖；
 * 仅监听本机回环地址，复用 CLI 的 Analyzer / GenTester 核心逻辑。
 */
public class WebServer {

    private static final String[] ANALYZE_FILES = {
            "功能清单.md", "dfd.mmd", "usecase.puml", "class.puml", "schema.sql", "preview.html"
    };

    private final Gson gson = new Gson();

    public void run(int port) throws IOException {
        String key = System.getenv("ZHIPU_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IOException("未设置环境变量 ZHIPU_API_KEY");
        }

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", ex -> safe(ex, this::handleIndex));
        server.createContext("/api/status", ex -> safe(ex, this::handleStatus));
        server.createContext("/api/analyze", ex -> safe(ex, this::handleAnalyze));
        server.createContext("/api/gentest", ex -> safe(ex, this::handleGentest));
        server.setExecutor(Executors.newFixedThreadPool(2));
        server.start();
        System.out.println("DevFlow Web 已启动: http://localhost:" + port + " （Ctrl+C 停止）");
    }

    private void handleIndex(HttpExchange ex) throws IOException {
        Path page = Paths.get("src", "devflow", "web", "index.html");
        if (!Files.exists(page)) {
            send(ex, 404, "{\"ok\":false,\"error\":\"未找到 src/devflow/web/index.html，请在项目根目录运行 serve\"}");
            return;
        }
        byte[] body = Files.readAllBytes(page);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.sendResponseHeaders(200, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    private void handleStatus(HttpExchange ex) throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        o.addProperty("service", "devflow-web");
        send(ex, 200, o.toString());
    }

    /** POST {"requirement": "..."} → 落盘为临时需求文件 → 复用 Analyzer → 返回生成文件内容 */
    private void handleAnalyze(HttpExchange ex) throws IOException, InterruptedException {
        if (!"POST".equals(ex.getRequestMethod())) {
            send(ex, 405, "{\"ok\":false,\"error\":\"仅支持 POST\"}");
            return;
        }
        JsonObject req = JsonParser.parseString(readBody(ex)).getAsJsonObject();
        String requirement = req.has("requirement") ? req.get("requirement").getAsString() : "";
        if (requirement.isBlank()) {
            send(ex, 400, "{\"ok\":false,\"error\":\"需求文本不能为空\"}");
            return;
        }
        long ts = System.currentTimeMillis();
        Path reqFile = Paths.get("work", "web", "req-" + ts + ".txt");
        Files.createDirectories(reqFile.getParent());
        Files.writeString(reqFile, requirement, StandardCharsets.UTF_8);

        String outDirName = "web-" + ts;
        new Analyzer().run(reqFile.toString(), outDirName);

        Path outDir = Paths.get("output", outDirName);
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        o.addProperty("outputDir", outDir.toString());
        StringBuilder names = new StringBuilder();
        for (String f : ANALYZE_FILES) {
            Path p = outDir.resolve(f);
            if (Files.exists(p)) {
                o.addProperty(f, Files.readString(p, StandardCharsets.UTF_8));
                names.append(f).append(" ");
            }
        }
        o.addProperty("files", names.toString().trim());
        send(ex, 200, o.toString());
    }

    /** POST {"file": "demo/Calculator.java"} → 复用 GenTester 闭环 → 返回闭环报告 */
    private void handleGentest(HttpExchange ex) throws IOException, InterruptedException {
        if (!"POST".equals(ex.getRequestMethod())) {
            send(ex, 405, "{\"ok\":false,\"error\":\"仅支持 POST\"}");
            return;
        }
        JsonObject req = JsonParser.parseString(readBody(ex)).getAsJsonObject();
        String file = req.has("file") ? req.get("file").getAsString() : "";
        Path src = Paths.get(file);
        if (file.isBlank() || !Files.exists(src) || !file.endsWith(".java")) {
            send(ex, 400, "{\"ok\":false,\"error\":\"请提供存在的 .java 文件路径（相对项目根）\"}");
            return;
        }
        new GenTester().run(file);

        String base = src.getFileName().toString().replaceAll("\\.java$", "");
        Path report = Paths.get("work", base, "report.md");
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        o.addProperty("report", Files.exists(report)
                ? Files.readString(report, StandardCharsets.UTF_8) : "(未找到报告文件)");
        send(ex, 200, o.toString());
    }

    private String readBody(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    /** 统一异常处理：任何失败都返回 JSON 错误而不是断开连接 */
    private void safe(HttpExchange ex, Handler h) {
        try {
            h.handle(ex);
        } catch (Exception e) {
            try {
                JsonObject o = new JsonObject();
                o.addProperty("ok", false);
                o.addProperty("error", String.valueOf(e.getMessage()));
                send(ex, 500, o.toString());
            } catch (IOException ignored) {
                // 连接已断开，无法回写
            }
        }
    }

    private interface Handler {
        void handle(HttpExchange ex) throws IOException, InterruptedException;
    }
}
