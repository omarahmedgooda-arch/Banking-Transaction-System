package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class RegisterPage extends BasePage {

    public RegisterPage(WebDriver driver) {
        super(driver);
    }

    private final By fullName = By.id("fullName");
    private final By email = By.id("email");
    private final By phone = By.id("phone");
    private final By username = By.id("username");
    private final By password = By.id("password");
    private final By createBtn = By.cssSelector("form button.btn.primary");

    public RegisterPage openPage() {
        open("/register");
        isDisplayed(fullName);
        return this;
    }

    public void fill(String name, String mail, String mobile, String user, String pass) {
        type(fullName, name);
        type(email, mail);
        type(phone, mobile);
        type(username, user);
        type(password, pass);
    }

    public void submit() {
        myClick(createBtn);
    }

    /** The red message under one field, e.g. fieldError("phone"). */
    public String fieldError(String fieldId) {
        return getText(By.xpath("//input[@id='" + fieldId + "']/following-sibling::p[contains(@class,'error-text')]"));
    }

    /** After a good sign-up the app opens "open your first account" on the profile page. */
    public boolean registered() {
        return isDisplayed(By.xpath("//*[contains(normalize-space(.),'Open') and contains(normalize-space(.),'account')]"))
                && !driver.findElements(By.id("fullName")).isEmpty() == false;
    }
}
