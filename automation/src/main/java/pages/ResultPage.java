package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** What shows after sending money: done, enter the code, or on hold. */
public class ResultPage extends BasePage {

    public ResultPage(WebDriver driver) {
        super(driver);
    }

    private final By title = By.cssSelector("main h1");

    /** Waits until the review screen is replaced by the result (done / code / hold), then reads its title. */
    public String title() {
        wait.ignoring(org.openqa.selenium.StaleElementReferenceException.class).until(d -> {
            String t = d.findElements(title).isEmpty() ? "" : d.findElements(title).get(0).getText().trim();
            return !t.isEmpty() && !t.equals("Review transfer") && !t.equals("Transfer") && !t.equals("Add money");
        });
        return getText(title);
    }

    public String reference() {
        return getText(By.xpath("//main//*[normalize-space(.)='Reference']/following-sibling::span[1]"));
    }

    public boolean codeShownOnScreen(String code) {
        return driver.getPageSource().contains(code);
    }

    /** After the one-time code the page changes from "Confirm it's you" to the result. */
    public String titleAfterCode() {
        wait.ignoring(org.openqa.selenium.StaleElementReferenceException.class)
                .until(d -> !title().equals("Confirm it's you"));
        return title();
    }

    public void enterCode(String code) {
        for (int i = 0; i < 6; i++) {
            type(By.id("otp-" + i), String.valueOf(code.charAt(i)));
        }
        myClick(By.cssSelector("main form button.btn.primary.block"));
    }

    public boolean hasItWasMeButton() {
        return isPresent(By.xpath("//main//button[normalize-space(.)='It was me' or normalize-space(.)='Yes, it was me']"));
    }

    public ReceiptPage openReceipt() {
        myClick(By.cssSelector("[data-testid='receipt-btn']"));
        return new ReceiptPage(driver);
    }
}
