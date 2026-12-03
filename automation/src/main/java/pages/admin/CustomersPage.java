package pages.admin;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import pages.BasePage;

/** Officer console: find a customer and lock / freeze / reset limits / reset PIN. */
public class CustomersPage extends BasePage {

    public CustomersPage(WebDriver driver) {
        super(driver);
    }

    public CustomersPage openPage() {
        open("/admin/customers");
        isDisplayed(By.cssSelector("input[type='search']"));
        return this;
    }

    public void search(String text) {
        type(By.cssSelector("input[type='search']"), text);
    }

    public void openCustomer(String username) {
        myClick(By.xpath("//main//button[contains(normalize-space(.),'@" + username + "')]"));
    }

    public void act(String buttonText) {
        myClick(By.xpath("//main//button[normalize-space(.)='" + buttonText + "']"));
    }
}
