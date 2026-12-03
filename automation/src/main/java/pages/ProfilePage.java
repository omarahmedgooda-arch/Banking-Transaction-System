package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** Profile: accounts list, transfer PIN, phone messages, change password, log out. */
public class ProfilePage extends BasePage {

    public ProfilePage(WebDriver driver) {
        super(driver);
    }

    private final By pinRow = By.cssSelector("[data-testid='pin-row']");
    private final By logout = By.xpath("//main//button[contains(@class,'tx')][normalize-space(.)='Log out']");
    private final By setPinSheet = By.cssSelector("[data-testid='set-pin']");

    public ProfilePage openPage() {
        open("/profile");
        isDisplayed(pinRow);
        return this;
    }

    public String pinStatus() {
        return getText(By.cssSelector("[data-testid='pin-row'] .badge"));
    }

    public void createPin(String password, String pin, String repeat) {
        myClick(pinRow);
        isDisplayed(setPinSheet);
        type(By.id("pin-pass"), password);
        type(By.id("pin-new"), pin);
        type(By.id("pin-new2"), repeat);
        myClick(By.cssSelector("[data-testid='set-pin'] button.btn.primary"));
    }

    public boolean pinSheetOpen() {
        return isPresent(setPinSheet);
    }

    public void logout() {
        myClick(logout);
    }

    public void openAccount(String type, String deposit) {
        myClick(By.xpath("//main//button[normalize-space(.)='Open account']"));
        myClick(By.xpath("//*[@role='dialog' or contains(@class,'sheet')]//*[contains(normalize-space(.),'" + type + "')][self::button or self::label][1]"));
        type(By.id("deposit"), deposit);
        myClick(By.xpath("//*[contains(@class,'sheet')]//button[contains(@class,'primary')]"));
    }

    public int accountCount() {
        return all(By.cssSelector("main button.between.inset")).size();
    }
}
