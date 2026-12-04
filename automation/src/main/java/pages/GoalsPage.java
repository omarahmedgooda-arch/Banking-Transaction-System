package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class GoalsPage extends BasePage {

    public GoalsPage(WebDriver driver) {
        super(driver);
    }

    public GoalsPage openPage() {
        open("/goals");
        isDisplayed(button("New goal"));
        return this;
    }

    public void createGoal(String name, String target) {
        myClick(button("New goal"));
        type(By.id("gname"), name);
        type(By.id("gtarget"), target);
        myClick(By.xpath("//*[contains(@class,'sheet')]//button[contains(@class,'primary')]"));
    }

    private By card(String name) {
        return By.xpath("//main//*[contains(@class,'card')][.//*[normalize-space(.)='" + name + "']]");
    }

    public boolean hasGoal(String name) {
        return isPresent(card(name));
    }

    public void addMoney(String name, String amount) {
        myClick(By.xpath("(//main//*[contains(@class,'card')][.//*[normalize-space(.)='" + name + "']]//button[normalize-space(.)='Add money'])[1]"));
        type(By.id("gamount"), amount);
        myClick(By.xpath("//*[contains(@class,'sheet')]//button[contains(@class,'primary')]"));
    }

    public String goalText(String name) {
        return getText(card(name));
    }

    public void openPlan(String name) {
        myClick(By.xpath("(//main//*[contains(@class,'card')][.//*[normalize-space(.)='" + name + "']]//button[contains(normalize-space(.),'plan')])[1]"));
    }
}
