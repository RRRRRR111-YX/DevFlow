/**
 * 教材实验7-1 示例：计算器类。
 * 故意保留一处实现错误：substract 方法写成了 result - 1（应为 result - n），
 * 用于演示 AI 测试闭环能否自动发现该错误并修复。
 */
public class Calculator {

    private static int result = 0;

    public void add(int n) {
        result = result + n;
    }

    public void substract(int n) {
        result = result - 1; // 故意保留的错误：应为 result - n
    }

    public void multiply(int n) {
        result = result * n;
    }

    public void divide(int n) {
        result = result / n;
    }

    public void square(int n) {
        result = result * n;
    }

    public void squareRoot(int n) {
        result = (int) Math.sqrt(n);
    }

    public void clear() {
        result = 0;
    }

    public int getResult() {
        return result;
    }
}
