package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** Ershein card: show details with the PIN, freeze, monthly limit, payments list. */
public class CardPage extends BasePage {

    public CardPage(WebDriver driver) {
        super(driver);
    }

    private final By number = By.cssSelector("[data-testid='vcard-number']");
    private final By cvv = By.cssSelector("[data-testid='vcard-cvv']");
    private final By showBtn = By.cssSelector("[data-testid='card-reveal']");
    private final By freezeBtn = By.cssSelector("[data-testid='card-freeze']");
    private final By payments = By.cssSelector("[data-testid='card-payments']");

    public CardPage openPage() {
        open("/card");
        isDisplayed(number);
        return this;
    }

    public String number() {
        return getText(number);
    }

    public String cvv() {
        return getText(cvv);
    }

    public PinPadPage show() {
        myClick(showBtn);
        return new PinPadPage(driver);
    }

    public void freezeOrUnfreeze() {
        myClick(freezeBtn);
        isDisplayed(TOAST);
    }

    public String paymentsText() {
        return getText(payments);
    }
}
