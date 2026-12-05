package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;

/** Chat with the coach (AI on the live site, built-in replies on the local copy). */
public class ChatPage extends BasePage {

    public ChatPage(WebDriver driver) {
        super(driver);
    }

    private final By input = By.cssSelector("main form input, main form textarea");
    private final By botBubbles = By.cssSelector("main .bubble.bot, main [class*='bot']");

    public ChatPage openPage() {
        open("/chat");
        isDisplayed(input);
        return this;
    }

    public int botCount() {
        return all(botBubbles).size();
    }

    public String send(String text) {
        int before = botCount();
        type(input, text);
        driver.findElement(input).sendKeys(Keys.ENTER);
        wait.until(d -> d.findElements(botBubbles).size() > before && d.findElements(By.cssSelector("[aria-label='typing']")).isEmpty());
        var list = all(botBubbles);
        return list.get(list.size() - 1).getText().trim();
    }
}
