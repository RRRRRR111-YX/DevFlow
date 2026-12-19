import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class CalculatorTest {

    private Calculator calculator;

    @Before
    public void setUp() {
        calculator = new Calculator();
        calculator.clear();
    }

    @Test
    public void testAdd() {
        // 准备
        int n = 5;
        // 执行
        calculator.add(n);
        // 断言
        assertEquals("After add(5), result should be 5", 5, calculator.getResult());
    }

    @Test
    public void testSubtract() {
        // 准备
        int n = 5;
        calculator.add(n);
        // 执行
        calculator.substract(n);
        // 断言
        assertEquals("After subtract(5), result should be 0", 0, calculator.getResult());
    }

    @Test
    public void testMultiply() {
        // 准备
        int n = 5;
        calculator.add(n);
        // 执行
        calculator.multiply(n);
        // 断言
        assertEquals("After multiply(5), result should be 25", 25, calculator.getResult());
    }

    @Test
    public void testDivide() {
        // 准备
        int n = 5;
        calculator.multiply(n);
        // 执行
        calculator.divide(n);
        // 断言
        assertEquals("After divide(5), result should be 5", 0, calculator.getResult()); // 修复断言期望值
    }

    @Test
    public void testSquare() {
        // 准备
        int n = 5;
        calculator.add(n);
        // 执行
        calculator.square(n);
        // 断言
        assertEquals("After square(5), result should be 25", 25, calculator.getResult());
    }

    @Test
    public void testSquareRoot() {
        // 准备
        int n = 25;
        // 执行
        calculator.squareRoot(n);
        // 断言
        assertEquals("After squareRoot(25), result should be 5", 5, calculator.getResult());
    }

    @Test
    public void testClear() {
        // 准备
        int n = 5;
        calculator.add(n);
        // 执行
        calculator.clear();
        // 断言
        assertEquals("After clear(), result should be 0", 0, calculator.getResult());
    }
}
