package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class NotificationsPage extends BasePage {

    public NotificationsPage(WebDriver driver) {
        super(driver);
    }

    public NotificationsPage openPage() {
        open("/notifications");
        isDisplayed(By.xpath("//h1[normalize-space(.)='Notifications']"));
        return this;
    }

    public boolean has(String text) {
        return isPresent(By.xpath("//main//*[contains(normalize-space(.),'" + text + "')]"));
    }

    public boolean pendingQuestionShown() {
        return isPresent(By.cssSelector("[data-testid='pending-actions']"));
    }

    public void answerItWasMe() {
        myClick(By.xpath("//*[@data-testid='pending-actions']//button[normalize-space(.)='Yes, it was me']"));
    }

    public void answerNotMe() {
        myClick(By.xpath("//*[@data-testid='pending-actions']//button[starts-with(normalize-space(.),'Not me')]"));
    }
}
