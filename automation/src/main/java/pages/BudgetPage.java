package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class BudgetPage extends BasePage {

    public BudgetPage(WebDriver driver) {
        super(driver);
    }

    public BudgetPage openPage() {
        open("/budget");
        isDisplayed(By.id("bud"));
        return this;
    }

    public void setBudget(String amount) {
        type(By.id("bud"), amount);
        myClick(By.cssSelector("main button.btn.primary.block"));
    }

    public String saveButtonText() {
        return getText(By.cssSelector("main button.btn.primary.block"));
    }
}
