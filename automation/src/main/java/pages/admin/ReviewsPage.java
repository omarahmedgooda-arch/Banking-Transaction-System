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

    /** One row of the queue, found by the transfer reference (TXN-...). */
    private By row(String reference) {
        return By.xpath("//main//table//tr[.//*[contains(normalize-space(.),'" + reference + "')]]");
    }

    public boolean has(String reference) {
        return isPresent(row(reference));
    }

    public void approve(String reference) {
        myClick(By.xpath("//main//table//tr[.//*[contains(normalize-space(.),'" + reference + "')]]//button[normalize-space(.)='Approve']"));
        waitGone(reference);
    }

    public void reject(String reference) {
        myClick(By.xpath("//main//table//tr[.//*[contains(normalize-space(.),'" + reference + "')]]//button[normalize-space(.)='Reject']"));
        waitGone(reference);
    }

    /** After a decision the row leaves the queue. */
    private void waitGone(String reference) {
        wait.until(d -> d.findElements(row(reference)).isEmpty());
    }
}
