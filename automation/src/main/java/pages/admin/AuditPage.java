package pages.admin;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import pages.BasePage;

public class AuditPage extends BasePage {

    public AuditPage(WebDriver driver) {
        super(driver);
    }

    public AuditPage openPage() {
        open("/admin/audit");
        isDisplayed(button("Verify integrity"));
        return this;
    }

    public void verify() {
        myClick(button("Verify integrity"));
    }

    public boolean has(String text) {
        return isPresent(By.xpath("//main//*[contains(normalize-space(.),'" + text + "')]"));
    }
}
