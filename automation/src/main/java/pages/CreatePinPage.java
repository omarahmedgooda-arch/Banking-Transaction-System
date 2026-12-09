package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** Right after the first login the customer chooses their own 6-digit transfer PIN (nobody is given one). */
public class CreatePinPage extends BasePage {

    public CreatePinPage(WebDriver driver) {
        super(driver);
    }

    public static final By PAGE = By.cssSelector("[data-testid='create-pin']");

    /** Waits for the app to send the customer to the Create PIN page. */
    public boolean isShown() {
        waitForUrl("/create-pin");
        return isDisplayed(PAGE);
    }

    public void create(String password, String pin, String repeat) {
        type(By.id("pin-pass"), password);
        type(By.id("pin-new"), pin);
        type(By.id("pin-new2"), repeat);
        myClick(By.cssSelector("[data-testid='create-pin'] [data-testid='set-pin'] button.btn.primary"));
    }
}
