package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The demo shop that charges the Ershein card (fixed items, 3-D Secure code). */
public class ShopPage extends BasePage {

    public ShopPage(WebDriver driver) {
        super(driver);
    }

    private final By payBtn = By.cssSelector("[data-testid='shop-checkout'] button[type='submit']");
    private final By codeInput = By.cssSelector("[data-testid='shop-3ds'] input");
    private final By devCode = By.cssSelector("[data-testid='shop-devcode']");
    private final By confirmBtn = By.cssSelector("[data-testid='shop-3ds'] button[type='submit']");
    private final By error = By.cssSelector("[data-testid='shop-error']");
    private final By done = By.cssSelector("[data-testid='shop-done']");

    public ShopPage openPage() {
        open("/shop");
        isDisplayed(By.cssSelector("[data-testid='shop-grocery']"));
        return this;
    }

    /** item: grocery (640), course (1,200), bill (385), gadget (950). */
    public void pay(String item, String cardNumber, String expiry, String cvv) {
        myClick(By.cssSelector("[data-testid='shop-" + item + "']"));
        type(By.id("sh-num"), cardNumber);
        type(By.id("sh-exp"), expiry.replace("/", ""));
        type(By.id("sh-cvv"), cvv);
        myClick(payBtn);
    }

    public boolean codeAsked() {
        return isPresent(codeInput);
    }

    public String testModeCode() {
        return getText(devCode).replaceAll("\\D", "");
    }

    public void confirm(String code) {
        type(codeInput, code);
        myClick(confirmBtn);
    }

    public String error() {
        return getText(error);
    }

    public boolean paid() {
        return isPresent(done);
    }
}
