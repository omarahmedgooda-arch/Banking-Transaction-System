package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class LoginPage extends BasePage {

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    private final By usernameInput = By.id("username");
    private final By passwordInput = By.id("password");
    private final By loginBtn = By.cssSelector("form button.btn.primary");
    private final By openAccountLink = By.cssSelector("a[href='/register']");

    public LoginPage openPage() {
        open("/login");
        isDisplayed(usernameInput);
        return this;
    }

    public void login(String username, String password) {
        type(usernameInput, username);
        type(passwordInput, password);
        myClick(loginBtn);
    }

    /** Logs in; on a new device it passes the second step with the e-mail code (shown on screen in test mode). */
    public HomePage loginSuccess(String username, String password) {
        login(username, password);
        SecondStepPage step = new SecondStepPage(driver);
        if (step.isShown()) {
            step.chooseEmailCode();
            step.enterCode(step.testModeCode());
        }
        return new HomePage(driver);
    }

    public String passwordValue() {
        return driver.findElement(passwordInput).getAttribute("value");
    }

    public RegisterPage goToRegister() {
        myClick(openAccountLink);
        return new RegisterPage(driver);
    }
}
