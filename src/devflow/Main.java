package devflow;

/**
 * DevFlow CLI 入口 —— AI 软件工程助手
 *
 * 当前版本：hello（连通性验证）、analyze（需求 → 设计文档）、gentest（JUnit 测试闭环）。
 */
public class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            return;
        }
        String cmd = args[0];
        switch (cmd) {
            case "hello":
                runHello();
                break;
            case "analyze":
                if (args.length < 2) {
                    System.err.println("用法: analyze <需求文本文件> [输出目录名]");
                    System.exit(1);
                }
                try {
                    new Analyzer().run(args[1], args.length > 2 ? args[2] : null);
                } catch (Exception e) {
                    System.err.println("[错误] " + e.getMessage());
                    System.exit(1);
                }
                break;
            case "gentest":
                if (args.length < 2) {
                    System.err.println("用法: gentest <Java源文件>");
                    System.exit(1);
                }
                try {
                    new GenTester().run(args[1]);
                } catch (Exception e) {
                    System.err.println("[错误] " + e.getMessage());
                    System.exit(1);
                }
                break;
            case "serve":
                int port = 8080;
                if (args.length > 1) {
                    try { port = Integer.parseInt(args[1]); }
                    catch (NumberFormatException nfe) { port = 8080; }
                }
                try {
                    new WebServer().run(port);
                } catch (Exception e) {
                    System.err.println("[错误] " + e.getMessage());
                    System.exit(1);
                }
                break;
            default:
                System.err.println("未知命令: " + cmd);
                System.out.println();
                printUsage();
                System.exit(1);
        }
    }

    /** 阶段0 验证：读取 API Key → 调用一次 GLM → 打印回复 */
    private static void runHello() {
        String key = System.getenv("ZHIPU_API_KEY");
        if (key == null || key.isBlank()) {
            System.err.println("[错误] 未设置环境变量 ZHIPU_API_KEY");
            System.err.println("请先在智谱开放平台 https://open.bigmodel.cn 注册并创建 API Key，然后：");
            System.err.println("  PowerShell:  setx ZHIPU_API_KEY \"你的Key\"  （设置后重开终端）");
            System.exit(1);
        }
        System.out.println("正在调用 GLM API（模型 glm-4-flash）...");
        LlmClient client = new LlmClient(key);
        String reply = client.chat("你是一个简洁的助手，只输出被要求的内容。",
                "用一句中文确认连接成功，并复述这句话：DevFlow 阶段0 验证通过。");
        System.out.println("GLM 回复: " + reply);
        System.out.println("[OK] API 连通性验证通过");
    }

    private static void printUsage() {
        System.out.println("DevFlow - AI 软件工程助手 (v0.1.0)");
        System.out.println();
        System.out.println("用法: java -cp out;lib/gson-2.10.1.jar devflow.Main <命令>");
        System.out.println();
        System.out.println("命令:");
        System.out.println("  hello                       验证 GLM API 连通性（阶段0）");
        System.out.println("  analyze <需求文件> [目录名]  需求 → 功能清单+DFD+用例图+类图+DDL（阶段1）");
        System.out.println("  gentest <Java文件>          Java 类 → JUnit 测试生成-运行-修复闭环（阶段2）");
        System.out.println("  serve [端口]                启动 Web 界面（默认 8080，阶段3）");
    }
}
