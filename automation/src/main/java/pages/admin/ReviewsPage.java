package pages.admin;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import pages.BasePage;

public class ReviewsPage extends BasePage {

    public ReviewsPage(WebDriver driver) {
        super(driver);
    }

    public ReviewsPage openPage() {
        open("/admin/reviews");
        isDisplayed(By.xpath("//h1[normalize-space(.)='Review queue']"));
        return this;
    }

    public boolean has(String reference) {
        return isPresent(By.xpath("//main//*[contains(normalize-space(.),'" + reference + "')]"));
    }

    public void approve(String reference) {
        myClick(By.xpath("(//main//*[contains(normalize-space(.),'" + reference + "')]/ancestor-or-self::*[.//button[normalize-space(.)='Approve']][1]//button[normalize-space(.)='Approve'])[1]"));
    }

    public void reject(String reference) {
        myClick(By.xpath("(//main//*[contains(normalize-space(.),'" + reference + "')]/ancestor-or-self::*[.//button[normalize-space(.)='Reject']][1]//button[normalize-space(.)='Reject'])[1]"));
    }
}
