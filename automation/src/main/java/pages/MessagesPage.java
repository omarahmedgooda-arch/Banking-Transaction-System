package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The simulated phone SMS inbox where codes arrive. */
public class MessagesPage extends BasePage {

    public MessagesPage(WebDriver driver) {
        super(driver);
    }

    public MessagesPage openPage() {
        open("/messages");
        isDisplayed(By.xpath("//h1[normalize-space(.)='Phone messages']"));
        return this;
    }

    public String latestMessage() {
        return getText(By.cssSelector("[data-testid='sms-list'] .sms-text"));
    }
}
