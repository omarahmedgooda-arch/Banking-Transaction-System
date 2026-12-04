package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** Add money (cash reference or card) and the cardless ATM code. */
public class MovePage extends BasePage {

    public MovePage(WebDriver driver) {
        super(driver);
    }

    private final By amount = By.id("amount");
    private final By submit = By.cssSelector("main form button.btn.primary.block");

    public MovePage openDeposit() {
        open("/move/deposit");
        isDisplayed(amount);
        return this;
    }

    public MovePage openWithdraw() {
        open("/move/withdraw");
        isDisplayed(amount);
        return this;
    }

    /** Cash at a branch / outlet: returns the reference the customer pays with. */
    public String cashReference(String money) {
        type(amount, money);
        myClick(submit);
        return getText(By.cssSelector("[data-testid='cash-ref']"));
    }

    /** Card top-up: fills the test card and returns once the 3-D Secure step shows. */
    public void cardTopUp(String money, String card, String expiry, String cvv) {
        myClick(By.xpath("//button[@role='tab'][contains(normalize-space(.),'card')]"));
        type(amount, money);
        type(By.id("card-number"), card);
        type(By.id("card-exp"), expiry);
        type(By.id("card-cvv"), cvv);
        myClick(submit);
    }

    public boolean threeDsShown() {
        return isPresent(By.cssSelector("[data-testid='three-ds']"));
    }

    public void approve3ds(String code) {
        type(By.id("card-otp"), code);
        myClick(By.cssSelector("[data-testid='three-ds'] button.btn.primary"));
    }

    public String resultText() {
        return getText(By.cssSelector("[data-testid='cash-result']"));
    }

    /** Cardless ATM: amount, then the PIN pad; returns the 6-digit ATM code. */
    public String atmCode(String money, String pin) {
        type(amount, money);
        myClick(submit);
        new PinPadPage(driver).enter(pin);
        return getText(By.cssSelector("[data-testid='atm-code']"));
    }

    public void submitOnly(String money) {
        type(amount, money);
        myClick(submit);
    }
}
