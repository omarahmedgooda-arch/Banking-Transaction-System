package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The demo ATM screen: "Cardless withdrawal" with mobile number + code (no login). */
public class AtmPage extends BasePage {

    public AtmPage(WebDriver driver) {
        super(driver);
    }

    public AtmPage openPage() {
        open("/atm");
        isDisplayed(By.id("atm-phone"));
        return this;
    }

    public void withdraw(String phone, String code) {
        type(By.id("atm-phone"), phone);
        type(By.id("atm-code"), code);
        myClick(By.cssSelector("form button.btn.primary"));
    }

    public String cash() {
        return getText(By.cssSelector("[data-testid='atm-cash']"));
    }
}
