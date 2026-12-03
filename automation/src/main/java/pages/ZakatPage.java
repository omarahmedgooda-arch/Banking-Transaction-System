package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class ZakatPage extends BasePage {

    public ZakatPage(WebDriver driver) {
        super(driver);
    }

    public ZakatPage openPage() {
        open("/zakat");
        isDisplayed(By.id("z-savings"));
        return this;
    }

    public void fill(String savings, String goldPricePerGram) {
        type(By.id("z-savings"), savings);
        type(By.id("z-goldPrice"), goldPricePerGram);
    }

    public String resultText() {
        return getText(By.xpath("(//main//*[contains(@class,'card')])[last()]"));
    }
}
