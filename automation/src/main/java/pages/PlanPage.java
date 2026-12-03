package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** "My monthly plan": built from real spending, downloadable as PDF. */
public class PlanPage extends BasePage {

    public PlanPage(WebDriver driver) {
        super(driver);
    }

    private final By plan = By.cssSelector("[data-testid='plan']");

    public PlanPage openPage() {
        open("/plan");
        isDisplayed(plan);
        return this;
    }

    public void setIncome(String amount) {
        type(By.id("income"), amount);
        myClick(By.xpath("//form//button[contains(@class,'primary')]"));
        wait.until(d -> getText(plan).contains("%"));
    }

    public String headline() {
        return getText(By.cssSelector("[data-testid='plan'] > p"));
    }

    public int stepsCount() {
        return all(By.cssSelector("[data-testid='plan'] ol li")).size();
    }

    public int categoryRows() {
        return all(By.cssSelector("[data-testid='plan'] tbody tr")).size();
    }

    public boolean pdfButtonShown() {
        return isDisplayed(By.cssSelector("[data-testid='plan-pdf']"));
    }
}
