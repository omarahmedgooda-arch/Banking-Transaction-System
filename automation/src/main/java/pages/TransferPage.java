package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class TransferPage extends BasePage {

    public TransferPage(WebDriver driver) {
        super(driver);
    }

    private final By toNumber = By.id("to");
    private final By toUser = By.id("toUser");
    private final By amount = By.id("amount");
    private final By note = By.id("note");
    private final By continueBtn = By.cssSelector("main form button.btn.primary.block");
    private final By sendBtn = By.xpath("//main//button[contains(@class,'primary') and starts-with(normalize-space(.),'Send')]");

    public TransferPage openPage() {
        open("/transfer");
        isDisplayed(amount);
        return this;
    }

    public TransferPage byUsername() {
        myClick(By.xpath("//button[@role='tab'][normalize-space(.)='Username']"));
        return this;
    }

    public TransferPage from(String last4) {
        myClick(By.xpath("//main//label[contains(normalize-space(.),'" + last4 + "')]"));
        return this;
    }

    public void fillNumber(String accountNumber, String money, String text) {
        type(toNumber, accountNumber);
        type(amount, money);
        if (text != null) {
            type(note, text);
        }
        myClick(continueBtn);
    }

    public void fillUsername(String username, String money) {
        byUsername();
        type(toUser, username);
        type(amount, money);
        myClick(continueBtn);
    }

    public String reviewText() {
        isDisplayed(sendBtn);
        return getText(By.cssSelector("main .card.stack"));
    }

    public PinPadPage send() {
        myClick(sendBtn);
        return new PinPadPage(driver);
    }
}
