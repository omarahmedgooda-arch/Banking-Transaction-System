package pages;

import org.openqa.selenium.Alert;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;

/** Life tools: gam'eya, debts and bill split. */
public class LifePage extends BasePage {

    public LifePage(WebDriver driver) {
        super(driver);
    }

    private final By gameyas = By.cssSelector("[data-testid='gameyas']");
    private final By debts = By.cssSelector("[data-testid='debts']");

    public LifePage openPage() {
        open("/life");
        isDisplayed(By.xpath("//button[normalize-space(.)='Debts']"));
        return this;
    }

    public void tab(String name) {
        myClick(By.xpath("//main//button[normalize-space(.)=\"" + name + "\"]"));
    }

    public void addGameya(String name, String monthly, String members, String myTurn, String payDay, String organizer) {
        myClick(By.xpath("//main//button[contains(normalize-space(.),'Add a gam')]"));
        type(By.id("gm-name"), name);
        type(By.id("gm-monthly"), monthly);
        type(By.id("gm-members"), members);
        type(By.id("gm-turn"), myTurn);
        type(By.id("gm-day"), payDay);
        type(By.id("gm-org"), organizer);
        myClick(By.xpath("//*[contains(@class,'sheet')]//button[contains(@class,'primary')]"));
    }

    public String gameyaText(String name) {
        return getText(By.xpath("//*[@data-testid='gameyas']//*[contains(@class,'card')][contains(normalize-space(.),'" + name + "')]"));
    }

    public String sheetError() {
        return getText(By.cssSelector(".sheet .error-text, .sheet [role='alert']"));
    }

    public String debtText(String person) {
        return getText(By.xpath("//*[@data-testid='debts']//*[contains(@class,'tx') or contains(@class,'card')][contains(normalize-space(.),'" + person + "')][last()]"));
    }

    /** "Paid" opens the browser's prompt: type the amount and press OK. */
    public void payDebt(String person, String amount) {
        myClick(By.xpath("(//*[@data-testid='debts']//*[contains(normalize-space(.),'" + person + "')]//button[normalize-space(.)='Paid'])[last()]"));
        Alert a = wait.until(ExpectedConditions.alertIsPresent());
        a.sendKeys(amount);
        a.accept();
    }
}
