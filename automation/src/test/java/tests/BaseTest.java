package tests;

import com.aventstack.extentreports.ExtentReports;
import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.MediaEntityBuilder;
import com.aventstack.extentreports.reporter.ExtentSparkReporter;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;
import utils.Api;
import utils.Config;

import java.lang.reflect.Method;
import java.time.Duration;

/**
 * Same idea as the course BaseTest: one ExtentReports for the whole run, a fresh Chrome per test,
 * PASS / FAIL / SKIP written to reports/ErsheinReport.html (with a screenshot when a test fails).
 */
public class BaseTest {

    public WebDriver driver;
    public SoftAssert soft;

    public static ExtentReports extent;
    public ExtentTest test;

    @BeforeSuite
    public void setupReport() {
        ExtentSparkReporter spark = new ExtentSparkReporter("reports/ErsheinReport.html");
        spark.config().setDocumentTitle("Ershein Automation - Status 404");
        spark.config().setReportName("Ershein (قرشين) UI Automation");

        extent = new ExtentReports();
        extent.attachReporter(spark);
        extent.setSystemInfo("Team", "Status 404");
        extent.setSystemInfo("Tester", Config.testerName());
        extent.setSystemInfo("Browser", "Chrome");
        extent.setSystemInfo("Website", Config.baseUrl());
        extent.setSystemInfo("OS", System.getProperty("os.name"));
        checkAppIsRunning();
    }

    /** Stops the run at once with a clear message if Ershein is not open (instead of 39 confusing failures). */
    private void checkAppIsRunning() {
        Exception last = null;
        for (int i = 0; i < 10; i++) { // the app may still be starting: try for 10 seconds
            try {
                if (Api.get(null, "/api/health").status() == 200) {
                    return;
                }
            } catch (Exception e) {
                last = e;
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        throw new IllegalStateException("Ershein is not running on " + Config.baseUrl()
                + ". Double-click run-for-automation.bat, keep its window open, then run the tests again.", last);
    }

    @BeforeMethod
    public void start(Method method) {
        Test t = method.getAnnotation(Test.class);
        String name = t != null && !t.description().isEmpty() ? t.description() : method.getName();
        test = extent.createTest(name).assignAuthor(owner(method)).assignCategory(method.getDeclaringClass().getSimpleName());

        driver = newDriver();
        soft = new SoftAssert();
        driver.get(Config.baseUrl() + "/login");
        if (!driver.getCurrentUrl().startsWith(Config.baseUrl())) {
            throw new IllegalStateException("Could not open " + Config.baseUrl() + ". Is run-for-automation.bat still open?");
        }
        // Tests run in English with the welcome slides and first setup already done.
        js("localStorage.clear(); sessionStorage.clear();"
                + "localStorage.setItem('ershein.prefs', JSON.stringify({lang:'en', theme:'light', onboarded:true, setupDone:true, tourDone:true, starterHidden:true}));");
        driver.navigate().refresh();
        test.info("Browser opened on " + Config.baseUrl());
    }

    @AfterMethod(alwaysRun = true)
    public void finish(ITestResult result) {
        if (test == null) {
            return;
        }
        if (result.getStatus() == ITestResult.FAILURE && driver != null) {
            String shot = ((TakesScreenshot) driver).getScreenshotAs(OutputType.BASE64);
            test.fail(result.getThrowable(), MediaEntityBuilder.createScreenCaptureFromBase64String(shot).build());
        } else if (result.getStatus() == ITestResult.FAILURE) {
            test.fail(result.getThrowable());
        } else if (result.getStatus() == ITestResult.SUCCESS) {
            test.pass("PASS");
        } else {
            test.skip(result.getThrowable() != null ? "SKIPPED: " + result.getThrowable().getMessage() : "SKIPPED");
        }
        if (driver != null) {
            driver.quit();
            driver = null;
        }
        test = null;
    }

    @AfterSuite(alwaysRun = true)
    public void finishReport() {
        if (extent != null) {
            extent.flush();
        }
    }

    // ---------- helpers for the tests

    /** Skips the login screen: logs in through the API and puts the session in the browser. */
    public void loginAs(String username, String password) {
        String token = Api.login(username, password);
        driver.get(Config.baseUrl() + "/login");
        js("sessionStorage.setItem('ershein.token', arguments[0]);", token);
        String device = Api.deviceToken(username);
        if (device != null) {
            js("localStorage.setItem('ershein.device', arguments[0]);", device);
        }
        driver.get(Config.baseUrl() + "/");
        test.info("Logged in as " + username);
    }

    public Object js(String script, Object... args) {
        return ((JavascriptExecutor) driver).executeScript(script, args);
    }

    private WebDriver newDriver() {
        ChromeOptions o = new ChromeOptions();
        if (!Config.debuggerAddress().isEmpty()) {
            o.setExperimentalOption("debuggerAddress", Config.debuggerAddress());
            return new ChromeDriver(o);
        }
        if (Config.headless()) {
            o.addArguments("--headless=new");
        }
        o.addArguments("--window-size=1280,900", "--lang=en");
        o.addArguments(Config.chromeArgs());
        WebDriver d = new ChromeDriver(o);
        d.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
        return d;
    }

    /** The package name is the team member who owns the module (tests.omarahmed -> Omar Ahmed). */
    private static String owner(Method m) {
        String p = m.getDeclaringClass().getPackageName();
        return switch (p.substring(p.lastIndexOf('.') + 1)) {
            case "omarahmed" -> "Omar Ahmed";
            case "youel" -> "Youel";
            case "asmaa" -> "Asmaa";
            case "omarmostafa" -> "Omar Mostafa";
            case "mohamedhany" -> "Mohamed Hany";
            case "mohamedshaaban" -> "Mohamed Shaaban";
            default -> "Status 404";
        };
    }
}
