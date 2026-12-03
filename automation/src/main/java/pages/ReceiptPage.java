package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class ReceiptPage extends BasePage {

    public ReceiptPage(WebDriver driver) {
        super(driver);
    }

    private final By receipt = By.cssSelector("[data-testid='receipt']");

    public String text() {
        return getText(receipt);
    }

    public String row(String label) {
        return getText(By.xpath("//*[@data-testid='receipt']//div[contains(@class,'rrow')][span[1][normalize-space(.)='" + label + "']]/span[2]"));
    }

    public boolean shareButtonShown() {
        return isDisplayed(By.cssSelector("[data-testid='receipt-share']"));
    }
}
