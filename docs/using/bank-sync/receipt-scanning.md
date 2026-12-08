# Receipt scanning

Tandem includes an offline **Receipt OCR Scanner** built directly into the transaction editor and accessible from app shortcuts, widgets, and iOS Control Center (`Scan receipt`).

- **Camera capture**: Tap **Scan receipt** when adding a transaction to photograph a paper receipt.
- **Share a photo**: Share an existing receipt photo or screenshot from your gallery or another app directly into Tandem.
- **100% on-device processing**: Tandem runs bundled TensorFlow Lite models locally on this device to locate text lines and read the **total amount**, **merchant name**, and **date**, then prefills the transaction form for you to verify before saving.
- **Receipt photos stay with the transaction**: with **Keep receipt photos** on under **Settings → Receipt photos** (off by default), the scanned photo is compressed (greyscale, about 100 KB by default) and saved with the transaction when you save it. Open the transaction to view, replace or remove it, or to add a photo to any transaction. Photos are encrypted with your planning details, travel only through the optional extension sync server and, unless you turn it off, Tandem backups, and are never sent to Actual. Deleting the transaction or the budget deletes its photos.

## Share an order confirmation or e-receipt

Share an order confirmation or e-receipt into Tandem from your mail app, a shop's app, or a file manager. Tandem reads plain text, an HTML email body, a saved `.html` or `.txt` file, or a PDF on this device and opens a new transaction with the **merchant**, **order date**, and **total** filled in. Nothing is sent over the network.

- **Items**: When the order lists two or more priced items, **Split by item** appears on the form, the same as after scanning a receipt. Shipping, tax, tips, and discounts are spread across the items by price.
- **Other currencies**: If the order was paid in a currency other than your budget's, Tandem leaves the amount empty, puts the order total (such as `USD 67.39`) in the notes, and asks you to enter the amount in your budget's currency.
- **PDFs**: On Android 15 and later, and on iPhone and iPad, Tandem reads the PDF's text. On older Android versions it reads the first page like a receipt photo.
- **Read-only and app lock**: Tandem waits until the app is unlocked, and doesn't open the form while the budget is read-only.

The result is a normal Actual transaction or split. Text that doesn't look like an order, such as a bank alert, is read as a [payment message](../automations/payment-messages.md) instead.
