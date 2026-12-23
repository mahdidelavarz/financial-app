# Persian finance UI

Use TidySense’s Sky principles for typography, spacing, light and dark surfaces and one primary action per screen. Give the finance app its own identity through a petrol balance card, fine copper lines and prominent figures.

![Light and dark account dashboards and transaction sheets](m1.png)

This generated concept illustrates layout. The [M1 examples](../mvp/01-account.md) govern amounts and behavior. Add explicit signs and type labels to the illustrated rows. Use transaction-type icons until categories exist.

## Compose theme

Colors must be easy to swap and try. Define each palette once, as a named set of light and dark values for the roles below. Hold the selected palette in observable state so that changing it recolors the running app. Screens read colors by role and never contain a color literal. Petrol, shown here, is the default. Edit or add palettes in [Palettes.kt](../../app/src/main/java/com/mahdidelavarz/finance/ui/theme/Palettes.kt).

| Role | Light | Dark |
| --- | --- | --- |
| Canvas | #F3F1EC | #0F1720 |
| Surface | #FFFFFF | #18222C |
| Raised surface | #FFFFFF | #1A2530 |
| Primary text | #1C2E34 | #EDE8DD |
| Balance card | #084B4B | #073D40 |
| On card | #FFFFFF | #FFFFFF |
| Income | #356E4E | #8CC7A1 |
| Expense | #96392F | #FFB4A5 |

Use Vazirmatn, Persian digits, RTL layout and Jalali dates. Start at 32sp for balances, 16sp for row amounts and 14sp for labels. Use 16dp page margins, 8dp gaps and 48dp minimum touch targets. Keep signs attached to numbers in mixed-direction text. Test large text and long amounts without truncating money.

## M1 screens

- **Account setup** asks for the name, bank, opening balance and timestamp. Collapse optional details. Show the currency unit next to the input.
- **Account home** shows a read-only balance, a visibility toggle and recent entries. Use ثبت تراکنش as the primary action. For an empty list, explain how to enter the first purchase. Defer tabs until there are multiple destinations.
- **Entry sheet** starts with هزینه selected. Offer درآمد and اصلاح موجودی. Adjustments require a direction. Show the amount, unit, date, time, optional title and description. Keep ذخیره accessible above the keyboard.
- **Corrections** open from an entry. Show the projected negative balance before confirmation. Offer a way to restore deleted records.

Build MoneyText, MoneyInput, BalanceCard and TransactionRow as needed. Give screen readers the transaction type, amount and unit. When a balance is hidden, remove its value from the accessibility description too.
