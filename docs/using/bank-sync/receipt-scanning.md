# Receipt scanning

![Add transaction form with the scan button next to Split transaction](../../images/screenshots/pages/page-add-light.webp)

Scan a paper receipt to fill in a new transaction. Tandem reads the photo on this device. Nothing is sent over the network to read it.

## Scan a receipt

1. Tap **Add transaction**, then **Scan receipt** next to **Split transaction**. You can also start a scan from **Scan a receipt** in the App Menu, the **Scan a receipt** app shortcut on Android or the **Scan receipt** control on iPhone and iPad. Started from any of these, or from the iPad menu bar or a keyboard shortcut, the camera opens straight away, or your photo library on a device without a camera.
2. From the form's button, tap **Take a photo**, or **Choose a photo** from your library. On a device without a camera, the library opens straight away.
3. While Tandem reads it, the photo shows with **Reading receipt** and "Finding the total, store and date on this device". Tap **Cancel** to stop.
4. Check what was filled in, then save.

You can also share a receipt photo or screenshot into Tandem from your gallery or another app. Tandem opens a new transaction and reads it the same way.

**Scan receipt** isn't offered for transfers.

## What Tandem reads

On Android, Tandem reads the text with machine-learning models bundled in the app. On iPhone and iPad it uses Apple's on-device text recognition. Then it looks for three things:

- **Total**: the amount on a line such as "Total", "Grand total", "Amount due" or "Balance due", ignoring subtotal, tax, tip, discount and change lines. If it finds none, it tries card or cash payment lines, then takes the largest amount on the receipt. Amounts need two decimal places, such as `12.50` or `12,50`.
- **Date**: the latest date on the receipt that isn't after today, between 2000 and 2099.
- **Store**: the first line near the top that is mostly letters and isn't an address, phone number, website or heading like "Receipt".

The total becomes the amount and the date becomes the transaction date. If the store matches one of your payees, Tandem picks that payee and suggests the category you usually use with it. If not, the store name goes in the notes so you can pick or add the payee yourself.

When it's done, the form says "Filled in from the receipt. Check the details before saving." If it found nothing, it says "No total found. Try a flatter, well-lit photo." If it couldn't read the photo at all, it says "Couldn't read this receipt."

## Split by item

When Tandem finds two or more priced items on the receipt, **Split by item** appears on the form with how many it found. Items are lines that end in a price, above the subtotal or total. Tax, tips, discounts, fees, shipping and payment lines aren't items, and neither are credits such as `-1.00`.

1. Tap **Split by item**.
2. Every item starts in the form's category. Tap an item to **Choose a category** for it.
3. Tap the cross next to a line that isn't really an item to leave it out. It shows **Left out**. Tap again to include it.
4. Tap **Split into** the number of categories.

Under the items, **Items** adds up the items you kept, **Tax and discounts** is the difference to the **Total**, and **Total** is the form's amount (or the sum of the items if the amount is empty). The total is shared across the items in proportion to their prices, so tax and discounts land on each item by price. Items in the same category become one part, and rounding never leaves the parts short of the total.

You need at least two categories. Until then the sheet says "Choose at least two categories to split." The result is a normal [split](../features/transactions.md#split-a-transaction) you can still change.

**Split by item** isn't shown for transfers, off-budget accounts, or once the transaction is already split.

## Photos on a transaction

With **Keep receipt photos** on (see [below](#receipt-photos)), a scanned photo stays with the new transaction. A **Receipt photo** row on the form says it's "Kept with this transaction when you save". Tap it to look at the photo, or tap its cross to leave it out.

On a saved transaction's details, the **Receipt** card shows the photo:

- Tap the photo to view it full screen. Pinch to zoom, drag to look around, and double-tap to zoom in or back out. Tap **Close** when done.
- Tap **Replace photo** to take or choose another.
- Tap **Remove photo**, then **Remove photo** again to confirm. It's removed from the transaction on every device and left out of future backups.
- With no photo yet, tap **Add receipt photo** to add one to any transaction.

A split keeps one photo for the whole split. While amounts are hidden, the photo is hidden too. Tap it to show it. With **Keep receipt photos** off, you can still view and remove existing photos, but not add or replace them. Photos can't be added, replaced or removed in [read-only mode](../security/app-lock.md#lock-editing-read-only-mode).

Photos are encrypted with your planning details. They travel only through the optional extension sync server and, unless you turn it off, Tandem backups, and are never sent to Actual. Deleting the transaction or the budget deletes its photos.

## Receipt photos

![Receipt photos page with Keep receipt photos on and the size, colour, age, storage limit and backup choices](../../images/screenshots/pages/page-receipt-photos-light.webp)

Open **Settings → Receipt photos**, under **Your data**, to choose what Tandem keeps. The row shows only when one of your own budgets is open, not the sample budget. Settings search finds the page too, for words like `greyscale` or `storage limit`, under the same rule. Opened from a link with the sample or no budget, the page says **Open your own budget** instead. On the page, **What Tandem keeps** shows how many photos this budget has, the space they take, and about how much 100 more receipts would take, based on your photos so far or the chosen size.

- **Keep receipt photos**: save the photo with its transaction. Off by default. When it's off, a scanned receipt is read and the photo is dropped.
- **Photo size**: **Small, about 60 KB**, **Standard, about 100 KB** (the default) or **High, about 250 KB**.
- **Colour**: **Greyscale** (the default) or **Full colour**.
- **Delete photos older than**: **Never** (the default), or 3, 6, 12 or 24 months.
- **Storage limit**: 100 MB, 250 MB, 500 MB, 1 GB or **No limit** (the default).
- **Include in backups**: put photos in Tandem backups. On by default. Extension sync always carries them, encrypted.
- **Delete all receipt photos**: deletes every receipt photo in this budget, on every device. Transactions stay as they are.

Tandem keeps every photo unless you choose an age or a storage limit. Then, before a device first deletes any, the **Receipt photos** page shows **Waiting for your OK** with how many photos are past the limits and when they were added, and Sync Center says so too:

- **Keep all** turns both limits off.
- **Remove** deletes those photos on every device. From then on this device deletes photos past the limits by itself, oldest first.

Each device asks for itself, and background sync deletes nothing on a device that hasn't been answered. Tandem asks again when more than 20 photos, or more than a quarter of them, would go at once, as a wrong clock could cause. Transactions stay. Limits set in an earlier version stay as they are and are asked about the same way. A device still on an earlier version deletes without asking.

A photo also goes 14 days after this device sees that its transaction was deleted. A transaction that's only missing from this device, as after a fresh download, keeps its photo. Photos are encrypted with your planning details and never sent to Actual.

If you use a Tandem extension sync server and the limit you choose is more than it has room for, a warning says about how much room the server has for this budget. Photos beyond that won't sync to your other devices, so choose a lower limit to keep them all in sync.

These settings can't be changed while [read-only mode](../security/app-lock.md#lock-editing-read-only-mode) is on.

To hear when Tandem deletes old photos, turn on **Receipt photo clean-up** under **Settings → Notifications**.

## Share an order confirmation or e-receipt

Share an order confirmation or e-receipt into Tandem from your mail app, a shop's app, or a file manager. On Android, choose **Add to Tandem** in the share sheet. Tandem reads plain text, an HTML email body, a saved `.html` or `.txt` file, a shared email message on Android, or a PDF on this device and opens a new transaction with the **merchant**, **order date**, and **total** filled in. The form says "Filled in from the order. Check the details before saving." Nothing is sent over the network.

- **Items**: When the order lists two or more priced items, [Split by item](#split-by-item) appears on the form, the same as after scanning a receipt. Shipping, tax, tips, and discounts are spread across the items by price.
- **Other currencies**: If the order was paid in a currency other than your budget's, Tandem leaves the amount empty, puts the order total (such as `USD 67.39`) in the notes, and asks you to enter the amount in your budget's currency.
- **PDFs**: On Android 15 and later, and on iPhone and iPad, Tandem reads the PDF's text. On older Android versions it reads the first page like a receipt photo.
- **Read-only and app lock**: Tandem waits until the app is unlocked, and doesn't open the form while the budget is read-only.

The merchant is matched to your payees the same way as a scanned store name. The result is a normal Actual transaction or split. Text that doesn't look like an order, such as a bank alert, is read as a [payment message](../automations/payment-messages.md) instead.

To split purchases you already have in your budget, import the store's order history instead: see [Order matching](order-matching.md).
