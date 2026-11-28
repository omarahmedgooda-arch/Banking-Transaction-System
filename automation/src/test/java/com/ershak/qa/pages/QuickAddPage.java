package com.ershak.qa.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The (+) sheet. Amount is typed on the on-screen keypad. */
public class QuickAddPage extends BasePage {
    public QuickAddPage(WebDriver driver) { super(driver); }

    public QuickAddPage open() {
        click(By.cssSelector("button.fab"));
        visible(By.cssSelector("[role='dialog']"));
        return this;
    }

    public QuickAddPage amount(String digits) {
        for (char ch : digits.toCharArray()) click(By.cssSelector("[role='dialog'] button[aria-label='" + ch + "']"));
        return this;
    }

    public QuickAddPage category(String englishName) {
        click(By.xpath("//div[@role='radiogroup']//button[@role='radio'][contains(normalize-space(.), '" + englishName + "')]"));
        return this;
    }

    public void save() { click(button("Save expense")); }
}
