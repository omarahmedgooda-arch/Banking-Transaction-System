package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class ExpensesPage extends BasePage {

    public ExpensesPage(WebDriver driver) {
        super(driver);
    }

    private final By search = By.cssSelector("input[type='search'], main input.input");
    private final By rows = By.cssSelector("main .card.list .tx");
    private final By total = By.xpath("//main//*[normalize-space(.)='Total']/following-sibling::*[1]");

    public ExpensesPage openPage() {
        open("/expenses");
        return this;
    }

    public void search(String text) {
        type(search, text);
    }

    public int rowCount() {
        isPresent(rows);
        return all(rows).size();
    }

    public boolean hasExpense(String text) {
        return isPresent(By.xpath("//main//*[contains(@class,'tx')][contains(normalize-space(.),'" + text + "')]"));
    }

    public void openExpense(String text) {
        myClick(By.xpath("(//main//*[contains(@class,'tx')][contains(normalize-space(.),'" + text + "')])[1]"));
    }

    public String totalText() {
        return getText(total);
    }
}
