package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The (+) sheet for logging an expense with the on-screen keypad. */
public class QuickAddPage extends BasePage {

    public QuickAddPage(WebDriver driver) {
        super(driver);
        isDisplayed(sheet);
    }

    private final By sheet = By.cssSelector("[role='dialog'].sheet");
    private final By saveBtn = By.xpath("//div[@role='dialog']//button[contains(@class,'primary') and contains(@class,'block')]");
    private final By note = By.cssSelector("[role='dialog'] input[maxlength='80']");

    public QuickAddPage amount(String digits) {
        for (char ch : digits.toCharArray()) {
            myClick(By.cssSelector("[role='dialog'] button[aria-label='" + ch + "']"));
        }
        return this;
    }

    public QuickAddPage category(String englishName) {
        By cat = By.xpath("//div[@role='radiogroup']//button[@role='radio'][contains(normalize-space(.),'" + englishName + "')]");
        if (!isPresent(cat)) {
            myClick(By.xpath("//div[@role='dialog']//button[contains(@class,'link-btn')]")); // "All categories"
        }
        myClick(cat);
        return this;
    }

    public QuickAddPage note(String text) {
        type(note, text);
        return this;
    }

    public void save() {
        myClick(saveBtn);
    }

    public boolean isOpen() {
        return isPresent(sheet);
    }
}
