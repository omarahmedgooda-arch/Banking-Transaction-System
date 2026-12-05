package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import utils.Config;

import java.time.Duration;
import java.util.List;

/**
 * Parent of every page (Page Object Model). Holds the driver, one explicit wait and the custom
 * actions every page uses, so no page calls driver.findElement directly.
 */
public class BasePage {

    public WebDriver driver;
    public WebDriverWait wait;
    public Actions action;

    public BasePage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        this.action = new Actions(driver);
    }

    // ---------- custom methods (same names as the course project)

    public void myClick(By locator) {
        WebElement el = wait.until(ExpectedConditions.elementToBeClickable(locator));
        try {
            el.click();
        } catch (org.openqa.selenium.ElementClickInterceptedException e) {
            // a sheet animation or the bottom bar is on top: scroll it into view and click with JS
            ((JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView({block:'center'}); arguments[0].click();", el);
        }
    }

    public void type(By locator, String value) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        el.sendKeys(Keys.chord(Keys.CONTROL, "a"), Keys.DELETE);
        el.sendKeys(value);
    }

    public String getText(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator)).getText().trim();
    }

    public boolean isDisplayed(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator)).isDisplayed();
    }

    /** True if the element shows up within 3 seconds; never throws. Use it for "should NOT be there" checks. */
    public boolean isPresent(By locator) {
        try {
            new WebDriverWait(driver, Duration.ofSeconds(3)).until(ExpectedConditions.visibilityOfElementLocated(locator));
            return true;
        } catch (org.openqa.selenium.TimeoutException e) {
            return false;
        }
    }

    public void selectByText(By locator, String text) {
        WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        new Select(element).selectByVisibleText(text);
    }

    public void selectCheckBox(By locator) {
        WebElement element = wait.until(ExpectedConditions.elementToBeClickable(locator));
        if (!element.isSelected()) {
            element.click();
        }
    }

    public void hover(By locator) {
        WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        action.moveToElement(element).perform();
    }

    public void waitForUrl(String part) {
        wait.until(ExpectedConditions.urlContains(part));
    }

    public void waitForText(By locator, String text) {
        wait.until(ExpectedConditions.textToBePresentInElementLocated(locator, text));
    }

    public List<WebElement> all(By locator) {
        return driver.findElements(locator);
    }

    public void open(String path) {
        driver.get(Config.baseUrl() + path);
    }

    /** Button by its visible text (the app runs in English during tests). */
    public static By button(String text) {
        return By.xpath("//button[normalize-space(.)='" + text + "' or .//span[normalize-space(.)='" + text + "']]");
    }

    /** The red message under a field or at the top of a form. */
    public static final By ERROR = By.cssSelector(".error-text:not(:empty), [role='alert']:not(:empty)");

    /** Waits for the first red message that has text and returns it. */
    public String errorText() {
        return wait.ignoring(org.openqa.selenium.StaleElementReferenceException.class).until(d -> d.findElements(ERROR).stream()
                .filter(e -> {
                    try {
                        return e.isDisplayed() && !e.getText().isBlank();
                    } catch (org.openqa.selenium.StaleElementReferenceException gone) {
                        return false;
                    }
                })
                .map(e -> e.getText().trim())
                .findFirst().orElse(null));
    }

    /** The small message that pops up at the bottom after an action. */
    public static final By TOAST = By.cssSelector(".toast");

    /** "EGP 1,234.50" or "1,234.50" -> 1234.50 */
    public static double money(String text) {
        String digits = text.replaceAll("[^0-9.\\-]", "");
        return digits.isEmpty() ? 0 : Double.parseDouble(digits);
    }
}
