package devflow;

/**
 * DevFlow CLI 入口 —— AI 软件工程助手
 *
 * 当前版本（阶段0）：仅提供 hello 命令验证 GLM API 连通性。
 * 后续版本计划：
 *   analyze &lt;需求文本&gt;   需求描述 → 功能清单 + DFD(Mermaid) + UML(PlantUML) + 建表 DDL
 *   gentest &lt;Java文件&gt;   Agent 生成 JUnit 测试 → 编译运行 → 失败回喂修复的闭环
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
        System.out.println("  hello     验证 GLM API 连通性（阶段0）");
        System.out.println("  analyze   需求描述 → 设计文档（开发中）");
        System.out.println("  gentest   Java 类 → JUnit 测试闭环（开发中）");
    }
}
