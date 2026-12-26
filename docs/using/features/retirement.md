# Retirement

![Retirement and savings with the beta notice, the at-a-glance setup and the savings rate](../../images/screenshots/pages/page-retirement-light.webp)

**Retirement and savings** tracks your retirement and tax-advantaged accounts country by country. It shows how much room is left in each plan this year, whether you're collecting your full 401(k) employer match, how much of that match is yours yet, whether your savings are likely to last, and how your savings rate and savings compare with common rules of thumb. Open it from **Retirement and savings** in the App Menu.

:::warning[Beta: not financial advice]

Retirement and savings is in beta. The App Menu entry and the page title carry a **Beta** badge, and the top of the page and of **Public pensions** say: **Retirement is in beta. Estimates may be wrong, so check them yourself. This isn't financial advice.** Check limits, room and estimates against your plan provider or tax authority before you act on them.

:::

Tandem reads contributions from the Actual accounts you link to each plan. Everything you enter here (plans, birth year, marital status, match, limits, pension estimates and assumptions) is kept in this budget's encrypted planning data, not in Actual, and can sync across your devices through the [Tandem extension sync service](../tandem-extension.md). Nothing here changes your Actual accounts.

Every number here uses Tandem's own keypad. Amounts fill in from the right, so `2`, `5`, `0`, `0` gives `25.00`. Press the decimal key to type a plain decimal instead: `2`, `5`, `0`, `0`, decimal key, `5` gives `2,500.50`. Percentages type as they read, so `5` is 5 % and `5.25` stays 5.25 %, with up to two decimals. If you type more decimals than a field takes, it says where it stops. Ages, years and counts have no decimal key. Opening a field and leaving it never changes what is saved.

:::info[On this page]

- [Set up your accounts](#set-up-your-accounts) → link your countries and Actual accounts
- [Progress at a glance](#progress-at-a-glance) → savings rate, savings by age, and on-track ring
- [Plans Tandem knows](#plans-tandem-knows) → US, Canada, India, UK, Australia, Germany, Netherlands, and EU
- [Contribution room](#contribution-room) → what counts, rollovers, and relief at source
- [Employer match and vesting](#employer-match-and-vesting) · [Room from CRA](#room-from-cra) · [Plan limits and allowances](#plan-limits-and-allowances)
- [Public pensions](#public-pensions) · [Will your money last?](#will-your-money-last)

:::

## Set up your accounts

The first time, the page shows **Track your retirement accounts**. Tap **Set up** to open **Retirement accounts**. Later, tap **Change accounts** at the bottom of the page to come back to it. Each step shows **Step 1 of 4** and so on, with **Continue** and **Back**.

1. **Where do you save?** Pick every country you have retirement or tax-advantaged accounts in. Each country card shows its flag, the EU flag for **European Union**, and lists its main plans.
   - **SUGGESTED** shows up to three countries: where you live now and have lived (from [Where you've lived](residence.md)), then the country of your budget's currency. Living or having lived in Czechia, Denmark, Hungary, Poland, Romania or Sweden suggests **European Union**, and so does a budget in Czech koruna, Danish krone, Hungarian forint, Polish złoty, Romanian leu or Swedish krona. Countries you've already picked aren't suggested.
   - **Find a country** searches by country name, code or plan name, so "RRSP" finds Canada. Czechia, Denmark, Hungary, Poland, Romania and Sweden lead to **European Union**, whose plans they use: type the start of a name, such as "pol", or the exact code, such as "PL".
   - **Browse 2 more countries** shows the rest. **Hide other countries** folds them away.
   - Tandem has plans for the United States, Canada, India, the United Kingdom, Australia, Germany and the Netherlands, and a general preset for other European Union countries. Pick the country yourself. Tandem never uses your location.
2. **Your United States accounts** (one step per country). Tick each plan you have. Less common plans sit behind **Advanced**. Under each ticked plan, pick the Actual accounts it's **Tracked in Actual as**. Pick every account that holds the plan, such as two TFSAs at different banks or a 401(k) and an old one you rolled over. Tap an account again to unlink it, or tap **Not in Actual** to unlink them all. Tandem preselects an account whose name looks right, such as one with "RRSP" or "401" in it. Open accounts are listed, off-budget ones first.
   - If the plan isn't in Actual, choose **Not in Actual**. Tandem suggests **Connect it** through [bank sync](../bank-sync/bank-connections.md) so it can read your contributions.
3. **A little about you.** Enter the **Year you were born** (optional). It sets catch-up limits as you get older and is needed for the retirement simulation. If you chose an HSA, pick your **Health coverage**: **Just me** or **Family**. Then pick your **Marital status**: **Single**, **Married or in a civil partnership** (assessed jointly where your country has joint assessment) or **Married or in a civil partnership, assessed separately**. If you save in the United States, it asks for your **Tax filing status** instead: **Single or head of household**, **Married filing jointly** or **Married filing separately**. See [Marital status](#marital-status).
4. Tap **Finish**.

Your marital status is one setting for all your plans, not one per plan. Plans you untick, and plans in a country you remove, stop being tracked. Plans you keep keep their match, limits and room figures.

To start over, tap **Clear retirement setup** at the bottom of the page and confirm. It removes your plans, pension estimates, spouse benefit, marital status and assumptions, and the page returns to **Track your retirement accounts**. Your accounts and transactions stay. In a read-only budget it's refused. **Undo** in the notice brings everything back.

## Progress at a glance

Three cards at the top of the page show how you're doing. They work from data on your device, so they also show offline. When **Hide amounts** is on, percentages and multiples still show but money is hidden.

### At a glance

A ring shows the chance your savings last to your plan-to age, from the same simulation as [Will your money last?](#will-your-money-last), with the percentage in the middle. Next to it, the result in words:

- **On track**: 85% or more.
- **Close**: 60% to 84%.
- **Needs attention**: below 60%.

Colour always comes with these words and the percentage, and screen readers hear all three, such as "72% chance your savings last to age 95: Close".

When saving more would help, a line such as **Saving $350 more a month brings this to about 81%.** shows what a little more does. The amount is a tenth of your monthly spending in retirement, rounded up to a multiple of 50. Tandem works it out from two quick runs of 500 paths each on the same market paths, so treat it as a rough guide.

Tap the card to edit your [assumptions](#assumptions). Before they're entered, it says **Enter a few assumptions to see whether your savings are likely to last.** with a **Set up** button. Without a birth year, it says **Add your birth year in retirement setup to see whether you're on track.** and tapping it opens setup.

### Savings rate

**Savings rate** shows what went into your plans this plan year, yours and your employer's together, as a share of your yearly salary, such as **10.5%** **of your salary**. A bar fills toward your target, **Target 15%** by default. Saving about 15% of pay, counting your employer's money, is a common rule of thumb. Below the bar, a line shows the amounts: **$8,000 from you and $2,500 from your employer, of a $100,000 salary**.

Tap the card to open **Savings targets**:

- **Target savings rate (%)**: the rate to aim for.
- **Yearly salary (optional)**: your salary. A new one is typed in the currency your plans share, or your budget's when they use different ones, and it stays in that currency even if you later link plans in another. Leave it blank to use the largest salary entered for a plan, such as your [401(k) employer match](#employer-match-and-vesting). When you enter one, it's used instead.

Tap **Save**. The targets are kept encrypted in Tandem. Nothing is written to Actual. They sync like your other planning data and show in change history as **retirement targets**.

The card works in one currency, chosen this way:

- With a salary entered here, it's the currency the salary was entered in, such as Canadian dollars when all your plans were Canadian, whatever your budget's currency. Plans you link later in another currency are converted into it.
- Otherwise it's the currency of the plan whose salary is used, such as US dollars for a 401(k). When plans in different currencies have salaries, they're compared at your latest [exchange rate](currencies.md) and the largest is used. A salary with no rate is never counted one for one: it's left out, and the card says which currency needs a rate.

When all your plans share a currency and no linked account has another currency set, no rate is ever needed.

Contributions are counted the same way as in [Contribution room](#what-counts-as-a-contribution), each plan in its own plan year, and an account linked to two plans counts once. An account with no currency set is taken to be in its plan's currency. Deposits in another currency, from an account whose currency is set or from a plan in another currency, are converted the same way as on [plan cards](#contribution-room). If a currency has no rate, those accounts are left out and the card says which currency needs one. Everything paid into EPS or a DPSP counts as your employer's, since only the employer pays in. Without a salary, the card says **Add your yearly salary to see your savings rate.**

### Savings by age

**Savings by age** shows the balances of the accounts linked to your plans as a multiple of your yearly salary, such as **2.4× your salary**, with a bar toward a rough rule of thumb for your age: about 1× your salary saved by 30, 3× by 40, 6× by 50, 8× by 60 and 10× by 67. Between those ages the target rises in a straight line (from nothing at 22), so the card shows, for example, **About 3.0× by age 40**. From 67 on it stays at 10×. Your own needs may differ.

It needs your birth year and a salary, and shows from age 23. Without them, it says **Add your birth year and yearly salary to compare your savings with your age.**, or names only the one that's missing. Tap that to add it. It uses the same currency as [Savings rate](#savings-rate), with each account in its own currency, or its plan's when none is set. Balances in another currency are converted with your [exchange rates](currencies.md). Any account with no rate is left out, and the savings rate card says which currency needs one.

Tap **Hide savings by age** to hide the card, and **Show savings by age** to bring it back.

## Plans Tandem knows

### United States

- **401(k)**: employer plan, including 403(b). A 457(b) has a limit of its own, so set it up as its own plan. Catch-up from age 50, and the larger catch-up for ages 60 to 63 from 2025. See [Employer match and vesting](#employer-match-and-vesting).
- **IRA**: Traditional and Roth IRAs combined under one limit. Catch-up from 50.
- **HSA**: health savings account. Self-only or family limit, from your **Health coverage** choice. Catch-up from 55. Your employer's contributions count toward the limit. A married couple with family coverage shares one family limit. See [Marital status](#marital-status).
- **Health FSA**: health flexible spending account through an employer.
- **Dependent care FSA** (under **Advanced**): per household, $7,500 from 2026, $5,000 before, and $10,500 for 2021 only. Married filing separately gets half: $3,750 from 2026, $2,500 before, and $5,250 for 2021. What your employer pays in counts toward the limit too.
- **457(b)** (under **Advanced**): a state or local government 457(b) plan. Its limit is the same as a 401(k)'s ($24,500 for 2026, $25,500 for 2027) but separate, so you can put the full amount into both. Catch-up from 50, and the larger catch-up for ages 60 to 63. What your employer puts in counts toward the limit, and the 401(k)'s overall cap doesn't apply. If you use the special catch-up in the 3 years before your plan's normal retirement age (up to twice the limit), enter your higher limit under [Plan limits](#plan-limits-and-allowances). It can't be combined with the age-50 catch-up in the same year.

### Canada

- **RRSP**: the yearly dollar limit, or your own room from your notice of assessment. Anything your employer pays in uses your room too. Deposits in the first 60 days of a year, from you or your employer, count toward the year before while that year's room lasts, as CRA lets you deduct them on that year's return. The rest count toward the year you made them. For example, if your 2026 room is used up by December and payroll adds $2,500 in January and February 2027, the 2026 card stays at 100% and the 2027 card counts the $2,500. The deadline is the 60th day of the year, moved to the Monday when it falls on a weekend: March 2 in 2026 and March 1 in 2027. The year before's room comes from the figures you entered under [Room from CRA](#room-from-cra) for that year, or a limit you set for it under [Plan limits](#plan-limits-and-allowances). Without either, Tandem can't tell how much room that year had left, so the deposits stay in the year you made them rather than risk showing more room than you have. Nothing counts back into the year you turn 71, since you can't pay into your own RRSP after December 31 of that year. Group RRSP deposits follow the same rule. See [Room from CRA](#room-from-cra).
- **TFSA**: yearly dollar limit ($7,500 for 2027), or room carried forward from CRA's figure. What an employer pays into a group TFSA is a taxable benefit paid into your own TFSA, so it uses your room like your own deposits.
- **Group RRSP** (under **Advanced**): an RRSP through work. What you and your employer put in uses your RRSP room.
- **RPP** (under **Advanced**): a registered pension plan through work. Its limit is the money purchase limit, which covers what you and your employer put in together. In a money purchase RPP that total also can't be more than 18% of your pay for the year. Tandem doesn't ask for your pay, so the card says so. If 18% of your pay is lower, enter it under [Plan limits](#plan-limits-and-allowances). What goes in lowers next year's RRSP room through a pension adjustment, which the room on your notice of assessment already includes. RPP contributions count in the calendar year, with no 60-day window. A deferred profit sharing plan (DPSP) has a lower limit of its own, so set it up as its own plan.
- **DPSP** (under **Advanced**): a deferred profit sharing plan. Only your employer pays in, so every deposit counts as employer money. The limit is half the money purchase limit: $16,905 for 2025, $17,695 for 2026 and $18,195 for 2027. It's also capped at 18% of your pay for the year. If that's lower, enter it under [Plan limits](#plan-limits-and-allowances). What goes in lowers next year's RRSP room through a pension adjustment, which the room on your notice of assessment already includes. The card also reminds you that a DPSP must pay out your vested money by the end of the year you turn 71.
- **FHSA** (under **Advanced**): first home savings account, $8,000 a year up to $40,000 for life.

With your birth year entered, age limits apply too:

- **RRSP** and **Group RRSP**: you can pay into your own RRSP until December 31 of the year you turn 71. Later years show no room, and the card says you can still pay into your spouse's RRSP until the year they turn 71.
- **TFSA**: room starts in the year you turn 18. Earlier years show no room, and the card says **No room yet: TFSA room starts in the year you turn 18.** Room also builds only for years you live in Canada. Tandem assumes you do.
- **FHSA**: you can open one from age 18. Years before you turn 18 show no room, and the card says **No room yet: you can open an FHSA from age 18.** The participation period ends with the year you turn 71. From the year you turn 72 the card shows no room, even with no history or CRA figures entered, and says **No new room: an FHSA's participation period ends with the year of its 15th anniversary or the year you turn 71.**

### India

Indian plans follow the April to March financial year, shown as **FY 2026–27**.

- **EPF**: Employees' Provident Fund. The limit is the ₹2.5 lakh a year of your own contributions whose interest stays tax-free.
- **PPF**: Public Provident Fund.
- **NPS (80CCD(1B))**: the extra NPS deduction beyond section 80C. It's only available under the old tax regime. The default new regime doesn't allow it, and the card says so. Section 80CCD(1B) of the 1961 Act is now section 124(3) of the Income-tax Act, 2025.
- **EPS** (under **Advanced**): Employees' Pension Scheme, the pension part of your employer's PF share. Only your employer pays in, so every deposit counts as employer money. The limit is 8.33% of wages up to the wage ceiling: ₹15,000 a year through FY 2025–26 (₹1,250 a month), ₹20,386 for FY 2026–27 as the ceiling rose from ₹15,000 to ₹25,000 a month on 17 September 2026 (five months at ₹1,250, September at ₹1,638 for 16 days at the old ceiling and 14 at the new, and six months at ₹2,083), and ₹24,996 from FY 2027–28 (₹2,083 a month).
- **VPF** (under **Advanced**): Voluntary Provident Fund. It shares EPF's ₹2.5 lakh limit.

### United Kingdom

UK plans follow the tax year from 6 April to 5 April, shown as **FY 2026–27**. A deposit on 5 April counts toward the tax year that ends that day.

- **Workplace pension**: the annual allowance, £60,000 a year from 2023–24 through 2027–28 (£40,000 from 2016–17 to 2022–23). It counts what you and your employer pay in. See [UK annual allowance](#uk-annual-allowance).
- **SIPP**: a self-invested personal pension. It shares the annual allowance with your workplace pension and uses relief at source.
- **ISA**: £20,000 a tax year across all your ISAs, including 2027–28.
- **Lifetime ISA**: £4,000 a tax year, which counts toward your ISA allowance. With an ISA set up too, the card never shows more room than the ISA allowance has left, so after £18,000 into ISAs it shows £2,000. You can open one from 18 to 39 and pay in until you're 50. The card shows the 25% government bonus on this year's payments (up to £1,000), and that taking money out before 60, other than for a first home, costs 25% of what you take out. Deposits whose payee or notes say "government bonus", "LISA bonus", "Lifetime ISA bonus" or "HMRC bonus" aren't counted as your payments. With only your birth year known, Tandem treats the tax year starting in the year you turn 50 as closed and shows no room left on the card. Tax years starting before the year you turn 18 show no room either, and the card says **No room yet: you can open a Lifetime ISA from age 18.** With an ISA set up too, your Lifetime ISA payments (not the bonus) also use up the ISA card's £20,000.

Unused annual allowance from the three previous years can be carried forward. Tandem doesn't work this out. Enter your higher limit under [Plan limits](#plan-limits-and-allowances).

### Australia

Australian plans follow the financial year from July, shown as **FY 2026–27**.

- **Super (concessional)**: the concessional cap, $32,500 for 2026–27 ($30,000 for 2024–25 and 2025–26). It counts employer money (the Super Guarantee, salary sacrifice, and deposits named as employer money) and personal contributions you claim a deduction for. Deposits whose payee or notes say "salary sacrifice" or "super guarantee" count as employer money. The card shows the Super Guarantee rate for the year (12% from 2025–26) and, with your birth year, your preservation age: 60 for anyone born from July 1964. To include unused cap carried forward, see [Unused super cap](#unused-super-cap).
- **Super (non-concessional)** (under **Advanced**): after-tax contributions you pay in yourself, four times the concessional cap ($130,000 for 2026–27, $120,000 for 2024–25 and 2025–26). Your [total super balance](#total-super-balance) sets how much you can bring forward, or whether your cap is nil. A fund can take these contributions until 28 days after the end of the month you turn 75, with no work test. With only your birth year, Tandem keeps the financial year starting in the year you turn 75 open, and from the next one the card shows no room.

Both can be linked to the same super account: your own deposits count as non-concessional and your employer's as concessional.

Personal contributions you claim a deduction for are concessional once you give your fund a notice of intent. Enter the amount under [Deduction claim](#deduction-claim): Tandem counts it toward the concessional cap as your part and takes it off the non-concessional cap. Tandem limits the claim to your personal contributions once across every account linked to either super plan, so it doesn't matter which plan links which account. The non-concessional card counts the personal contributions in its own linked accounts, but never more than your personal contributions across every super account minus the claim. A claim covered by personal money in another fund doesn't reduce it. With personal contributions but no claim entered for this or last financial year, the cards say **Claiming a tax deduction for personal contributions in FY 2026–27? Enter the amount in Plan limits**.

#### Total super balance

Your total super balance at the end of 30 June before a financial year sets that year's non-concessional cap and bring-forward, and whether you can carry forward unused concessional cap. Tandem works it out from every account linked to a super plan: each account's balance today, less what moved in it after that 30 June. An account counts only when it has a transaction, or its starting balance, on or before that day. Accounts in another currency use the rate on or before that day.

The non-concessional card shows the balance and what it allows. These are the figures for FY 2026–27, from your balance on 30 June 2026:

| Total super balance                  | Non-concessional cap        |
| ------------------------------------ | --------------------------- |
| Under $1.84 million                  | $390,000 over three years   |
| $1.84 million to under $1.97 million | $260,000 over two years     |
| $1.97 million to under $2.1 million  | $130,000, no bring-forward  |
| $2.1 million or more                 | Nil: the card shows no room |

For FY 2025–26 the thresholds are $1.76 million, $1.88 million and $2 million, with a $120,000 cap ($360,000 over three years). For FY 2024–25 they are $1.66 million, $1.78 million and $1.9 million. The top threshold is the general transfer balance cap: $1.9 million for 2023–24 and 2024–25, $2 million for 2025–26 and $2.1 million from 2026–27. Bringing forward is open only while you're under 75, and the card shows the most you may put in during the year. It doesn't track a bring-forward period you started earlier.

With a balance of $500,000 or more, the concessional card says **No unused cap carried forward** and uses the yearly cap, even if you entered an amount under [Unused super cap](#unused-super-cap).

If an account's balance on that day can't be found, the cards say **No super balance found for 30 June 2026** and link to [Plan limits](#total-super-balance-in-plan-limits). Tandem never takes a missing balance as $0. While your transactions load, the super cards leave out the room, the deduction and the balance notes rather than guess. If they can't load, the cards say **Couldn't load the transactions in your super accounts** instead. Until you enter one, the non-concessional card shows the yearly cap without bring-forward, and an unused cap you entered still counts.

### Germany

- **Riester**: up to €2,100 a year can be deducted, your own payments and the state allowances together. From 2027 it's €1,800 of your own payments plus the allowance, so Tandem uses €2,340: €1,800 plus the largest basic allowance of €540. Child allowances (up to €300 a child) and the one-off €200 bonus for under-25s add to it. Enter your higher limit under [Plan limits](#plan-limits-and-allowances).
- **Rürup (Basisrente)**: the most a single person can deduct, €32,308 for 2027 (€30,826 for 2026). It doubles to €64,616 (€61,652 for 2026) for a married couple or civil partners assessed jointly. If you're employed, your and your employer's statutory pension contributions use part of it. Enter your own limit under [Plan limits](#plan-limits-and-allowances).

### Netherlands

- **Lijfrente (jaarruimte)**: the limit is the highest jaarruimte anyone can have, €35,589 for 2026. Your own jaarruimte is usually lower. Work it out with the Belastingdienst's calculator and enter it under [Plan limits](#plan-limits-and-allowances), adding any reserveringsruimte you use.

### Other European Union countries

The preset also covers Czechia, Denmark, Hungary, Poland, Romania and Sweden: living in one of them counts as living in the European Union. Rules differ from country to country, so the **European Union** preset has no published limits. Enter each year's limit under [Plan limits](#plan-limits-and-allowances). Until you do, the card shows what you put in and **Enter this plan's limit for 2026 under Advanced**.

- **Occupational pension**: a pension through work.
- **Private pension**: a private pension or PEPP.

EU countries don't all use the euro, so these plans have no currency of their own: amounts show in the linked account's currency, or your budget's, such as **PLN 3,000** for a budget kept in złoty. A linked account with no currency set is taken to be in your budget's currency. The plan's amounts are in its first linked account's currency, and any account in another currency is converted into it with your [exchange rates](currencies.md), or left out until there's a rate.

Amounts on plan cards are whole units in the plan's own currency, such as CA$ for Canadian plans, £, € and A$, and ₹ with lakh grouping for Indian plans.

When a linked account's currency is set and differs from its plan's, such as a euro account linked to a 401(k), each deposit and withdrawal is converted into the plan's currency with your [exchange rates](currencies.md), at the latest rate on or before its date (or the earliest rate, for anything older). If that currency has no rate, the account's money is left out rather than counted one for one, and the card says **Add a rate for EUR to include those accounts in the total.** An account with no currency set is taken to be in its plan's currency, so nothing is converted. The 401(k) match on [Extra money](extra-money.md) converts the same way.

## Contribution room

The page groups plans under each country, in the order you picked them. If [Where you've lived](residence.md) says you live somewhere else now, the country shows **You don't live here now. These plans keep their history. Check the rules before paying in.**

Each plan card shows:

- **Linked to** the Actual accounts, such as **Linked to TD TFSA, Wealthsimple TFSA**, or **No Actual account linked**.
- **Room left in 2026**: what you can still put in this year.
- **Your limit**: the year's limit for you, including any catch-up for your age and your [marital status](#marital-status). When your marital status changed it, a line under the bar says why, such as **Halved: married filing separately**.
- A bar showing how much of your limit you've used. A 401(k)'s bar is full once no room is left, including when everything paid in reaches the overall cap through your employer's match.
- **$2,000 put in**, or **$2,000 from you and $500 from your employer**. With no linked account: **Link an Actual account to read contributions.**

Room left is your limit minus what counts toward it, never below zero. When more went in than your limit allows, the card says **Over the limit in 2026** with the amount over, fills the bar in red and notes **Paying in more than the limit can bring a tax charge. Check the plan's rules for fixing an excess.** A 401(k) is over when your deferrals pass your limit, the overall cap or your pay.

When your age or the end of a plan's participation period leaves no room, such as an RRSP after the year you turn 71 or a Lifetime ISA from 50, the card shows why in place of the limit and the bar, for example **No room yet: TFSA room starts in the year you turn 18.**

When a later year has no published limit yet, the card says, for example, **2027 limits aren't published yet. Showing the 2026 limits.**

Each card shows the exact dates of the plan year it covers, in your device's date format: for example 1 January 2026 – 31 December 2026, 1 April 2026 – 31 March 2027 for an Indian plan, 6 April 2026 – 5 April 2027 for a UK plan, or 1 July 2026 – 30 June 2027 for an Australian one.

When your linked accounts have deposits from earlier years, year pills at the top let you look back: **This year**, **Last year**, **2 years ago** and so on. Each pill counts in each plan's own years, so in February 2027 **This year** is 2027 for a US plan and FY 2026–27 for an Indian one.

### What counts as a contribution

Tandem reads every transaction in the plan's linked accounts, adds them up for each plan year and sorts them:

- **Your contributions**: anything that goes in and isn't one of the kinds below. These use up room.
- **Employer money**: deposits whose payee or notes say "employer", "match", "company contribution", "profit sharing", "safe harbor" or "nonelective". Shown on the card. They use room only where the law counts them: an HSA, a dependent care FSA, an RRSP, a Group RRSP, an RPP, a group TFSA, EPS, a UK workplace pension or SIPP, and concessional super. A 401(k) counts them toward its overall cap. See [401(k) room](#401k-room).
- **Growth**: entries whose payee or notes mention dividends, interest, capital gains, distributions, reinvestment, gains, market value, valuation, fees or reconciliation. Not counted.
- **Moves between your own plans**: transfers to or from another account linked to a plan count only when the tax rules treat the move as new money in the plan it goes to.

  <details>
  <summary>See which moves count as rollovers vs. new contributions</summary>

  **Not counted (rollovers and transfers)**:
  - Within one plan (such as from one TFSA, IRA or SIPP to another, including a Roth conversion)
  - A 401(k), governmental 457(b) or IRA → any of those
  - A SIPP, workplace pension or any other pension (such as a 401(k), super or an EU pension) → a SIPP or workplace pension
  - A Lifetime ISA → an ISA (HMRC treats this as a Lifetime ISA withdrawal, so before 60 the 25% government withdrawal charge applies)
  - An RRSP, group RRSP or RPP → any of those
  - A DPSP → an RRSP, group RRSP or RPP
  - An FHSA → an RRSP or group RRSP
  - Between super funds
  - EPF or VPF → either or into NPS
  - Between an occupational and a private pension in the EU

  **Counted as a withdrawal and new contribution**:
  - An ISA → a SIPP or workplace pension counts as your payment and uses the annual allowance
  - An ISA → a Lifetime ISA uses the Lifetime ISA's £4,000 limit, but not the ISA allowance again
  - An IRA → an HSA uses HSA room
  - A TFSA → an RRSP gives the TFSA room back next year and uses RRSP room
  - An RRSP → an FHSA uses FHSA room

  For a TFSA, a move between two TFSAs holds only for a direct transfer between institutions. Money you take out and put into another TFSA yourself is a withdrawal and a new contribution, which Tandem can't tell apart from a transfer in Actual.

  </details>

- **Relief at source**: your provider claims 20% basic-rate relief from HMRC for what you pay in, and it arrives later as its own deposit. In a SIPP or workplace pension, a deposit is relief only when it comes from a payee picked under **Tax relief comes from** (see [UK annual allowance](#uk-annual-allowance)) and isn't a transfer from another account in your budget. With no payee picked, no deposit is relief.
- **Pension transfers in**: in a SIPP or workplace pension, a deposit from a payee picked under **Transfers in come from** is a pension moved in from another scheme. It isn't a contribution, so it uses no allowance. Moves from another account linked to a plan follow [Moves between your own plans](#what-counts-as-a-contribution). Any other deposit, such as one named "Transfer" or "Bank transfer", is a payment of yours.
- **SIPP relief**: on a SIPP's card, and on a workplace pension's card for an account linked to a SIPP but not to the workplace pension (such as one shared by a SIPP and an ISA), each payment of yours counts with its relief added (£80 → £100) in the tax year you pay it. Money moved in from a linked plan that isn't a pension, such as £8,000 from a linked ISA, is your payment too and counts as £10,000. Employer money counts as it is, and money moved in from any linked pension, such as a 401(k), super or an EU pension, is a transfer and isn't counted. A relief deposit isn't counted again up to the relief already added for payments made before it, or up to 3 days after it. Any relief beyond that, such as relief on a move from a linked ISA, counts as it is, in the tax year set out under workplace pension relief.

  :::tip[Record net payments only]

  **Record each payment at what you paid, not with the relief already added.**

  :::

  This assumes your payments are within the relief limit: the greater of £3,600 and your UK earnings for the year, counted with relief added.

- **Workplace pension relief**: payroll deposits can mix your money and your employer's, so they count as they are, including in an account linked to both a workplace pension and a SIPP. A relief deposit counts when it arrives, in the tax year of the payments it's for, depending on **Your provider adds tax relief**:
  - **When HMRC pays it** (the default): Tandem follows HMRC's claim cycle. A provider's claim made in a month covers tax months (6th to 5th) up to the one ending on the 5th of that month, and HMRC pays it on the 21st of the next month. So relief that lands on a day D counts in the tax year of the tax month ending on the 5th of the month before the month of D minus 20 days. For example, relief landing on 21 May (or on 30 May after a provider's delay) covers up to 5 April and counts in the tax year that ended then. Relief landing on 21 June covers up to 5 May and counts in the new tax year.
  - **Straight away**: relief that lands on the day of a payment of yours into the same account, or up to 3 days after one, counts in that payment's tax year. Relief that lands later follows the claim cycle above.

  Until the relief lands, the current tax year shows a little less used than it will. A scheme that claims relief once a year, after the year ends, has it paid months later. That relief counts in the tax year the claim cycle gives, which can be a year late.

- **Withdrawals**: money going out, including entries that say "withdrawal", "redemption" or "payout", and money taken out with a fee deducted from it, such as "Cash after a $5 fee", "less fee" or "net of fees". Not counted against room, but a TFSA gets it back the next year. Tandem checks the withdrawal words first, then the growth words other than fees, then a fee deducted, then fees. A fee deducted ("after", "less" or "net of" followed within a few words by "fee" or "fees") counts only when no fee is named earlier in the payee and notes. So "Wire out net of fees, fee $25" is a withdrawal, but "Market value change net of fees" and "Interest less fees" are growth, and so is a fee taken out on its own, such as "Account fee", "Withdrawal fee" or "Management fee, after fee waiver", since a fee paid from inside a TFSA doesn't give room back.

These words match whole words, so a payee such as "Marketing Ltd" or "Matcha Co" isn't read as growth or employer money.

### Plans that share room

A **Group RRSP** uses your RRSP room, and **VPF** uses EPF's limit. When you have both, the shared plan has no card of its own. Its deposits are added to the main plan's card, which says **Includes Group RRSP, which shares this room**.

### 401(k) room

A 401(k) has two limits. Your own deferrals can't pass your limit (with catch-up). Employer money doesn't count toward it. Everything that goes in, from you and your employer, also has an overall yearly cap: the lower of $70,000 for 2025, $72,000 for 2026 or $75,000 for 2027, and your pay, with catch-up on top. Catch-up stays available even when employer money alone reaches that cap. Your own deferrals, catch-up included, also can't be more than your pay, so at 55 on a $20,000 salary you can defer $20,000 at most, not $32,500. Room left is the smallest of these.

For your pay, Tandem uses the salary you entered under [Employer match](#employer-match-and-vesting). Without one, it uses the yearly salary from [Savings rate](#savings-rate): as entered when it's in US dollars, such as when all your plans are American, or converted to dollars at your latest [exchange rate](currencies.md). Once employer money is in the account, or when your salary is below your limit, the card shows the overall cap and which salary it used, for example **Everything paid in for 2026, yours and your employer's, is capped at $72,000, the lower of the yearly limit and the salary you entered for your employer match.** Without either salary it uses the dollar limit alone and says so.

## Marital status

Some limits depend on whether you're married. You answer once in [setup](#set-up-your-accounts), and every plan uses it. Until you answer, Tandem uses the limits for a single person. **Married filing separately** in the US and **assessed separately** elsewhere are the same choice, so a couple taxed separately in both countries picks it once.

- **Dependent care FSA**: married filing separately halves the household limit. The card says **Halved: married filing separately**.
- **HSA**: when you're married and pick **Family** coverage, you and your spouse share one family limit. Setup asks for **Your share of the family HSA limit, in percent**: half each unless you agree otherwise. Each of you keeps your own catch-up from 55. The card says, for example, **Shared with your spouse: your 50% of the family limit**.
- **Rürup (Basisrente)**: married and assessed jointly, the maximum doubles. The card says **Doubled: married, assessed jointly**. If you pick **Married or in a civil partnership, assessed separately**, it doesn't double.

Other plans get a note instead of a different number:

- **IRA**, married filing jointly: a spouse with little or no earned income can still pay into their own IRA, a spousal IRA, up to the same limit.
- **IRA**, married filing separately: if you lived with your spouse at any time in the year, Roth IRA room phases out between $0 and $10,000 of income, so most Roth contributions aren't allowed. Tandem doesn't track income, so it shows this as a note and keeps the full limit.
- **Riester**: a spouse who isn't eligible in their own right can still get the state allowance through you by paying at least €60 a year (€120 from 2027) into their own contract. Your deductible maximum then rises by the same amount. This applies whether you're assessed jointly or separately.
- **RRSP**: paying into a spousal RRSP uses your own deduction room, not your spouse's.
- **Super (non-concessional)**: money your spouse pays into your super counts against your cap, not theirs.

Married people in the US can also add a [Social Security spousal benefit](#social-security-spousal-benefit) under **Public pensions**.

UK, Indian and the other plans are per person, so marital status doesn't change them. A limit you enter under [Plan limits](#plan-limits-and-allowances) replaces the published one, so no reason is shown for it. **Plan limits** shows the same reason under each field.

Your marital status is kept in this budget's encrypted planning data, never in Actual. It works without the extension sync service and, with it, syncs to your other devices. Change history shows it as **marital status**.

## Employer match and vesting

On a **401(k)** card, a line shows the match:

- **Set up your employer match** when you haven't entered one.
- **About $1,200 of employer match still available this year, estimated from the match you entered** when putting in more would earn more match.
- **Full employer match on track** when what you've put in this year already collects all of it.

Tap the line to open **Employer match**:

1. Start from a common formula: **50% of the first 6% of pay**, **100% of the first 3%, 50% of the next 2%**, **100% of the first 4% of pay** or **100% of the first $1,000, 50% of the next $1,000**.
2. Or build your own under **Match tiers**. Tiers are applied in order to what you put in. For each tier (**First tier**, then **Then**), enter **Employer adds (%)** and the band it applies to: **Of the next (% of pay)** or **Of the next ($)**, switched with **% of pay** and **Dollar amount**, which clears the size so a percent never turns into dollars. Tap **Add a tier** or **Remove tier**.
3. Enter **Yearly match cap ($, optional)** if your employer caps the match.
4. Enter **Your yearly salary ($)** and **You plan to contribute (% of pay)**.
5. Tap **Save match**.

**Preview for 2026** shows the match at your planned contribution: **At 6% you put in $9,000.**, **Your employer adds $4,500.**, and either **That collects the full match.** or how much to put in to collect the rest.

Tandem works out the match on salary up to the IRS compensation limit for the year.

### Which deposits are the employer's

The match you enter is used for estimates only. Tandem counts employer money once it's in the linked account as a deposit named as employer money. See [What counts as a contribution](#what-counts-as-a-contribution). Until then, every deposit counts as yours. If your provider pays the match in the same deposit as your own money, split the transaction in Actual and name the employer part, such as "Employer match".

### Vesting

Employer money can take a few years to become yours. Under **Advanced** on **Employer match**:

1. Pick a **Vesting schedule**: **Right away**, **3-year cliff** (all of it after 3 years) or **6-year graded** (20% after 2 years, 20% more each year, all of it after 6).
2. Or enter your employer's own steps: **After (years)** and **Yours (%)**. Tap **Add a step** or **Remove step**.
3. Enter the **Year you joined** and the **Month you joined**. Service counts from that month. Without a month, Tandem counts from December of that year, so it never overstates your service.

While some of it isn't yours yet, the 401(k) card shows, for example, **$3,000 of the employer's $5,000 so far is yours. All of it will be yours from Jun 2028.** It counts all employer money in the linked account up to the year you're looking at.

## Room from CRA

For Canadian plans, Tandem can use your own room instead of the yearly dollar limit. Open **Room from CRA** from the link on an **RRSP**, **Group RRSP**, **TFSA** or **FHSA** card.

### RRSP

Your RRSP room is 18% of last year's earned income, up to the yearly limit, less any pension adjustment from a workplace plan, plus unused room from earlier years. First pick the year: **RRSP room for 2026** (this year, picked to start with) or **RRSP room for 2025** (last year). Then enter, from the notice of assessment for the year before it:

- **Earned income in 2025**
- **Pension adjustment (T4 box 52)**
- **Unused room carried forward**

Tandem shows the result as **RRSP room for 2026**. It should match the RRSP deduction limit on your notice of assessment. Group RRSP deposits count against it too. With only a Group RRSP set up, these figures go on the Group RRSP card instead. Tap **Save**.

Tandem keeps each year's figures separately. What you type for one year stays when you switch to the other, and **Save** saves both. A year you didn't change stays as it was. Saving TFSA or FHSA room on the same screen leaves them alone. Each year's room uses its own figures, and early deposits in the next year are measured against them, as described under **RRSP** above. Years without figures use the yearly dollar limit. From January until your new notice arrives, this year's card shows the yearly limit and **Work out your own room from your notice of assessment**, while last year's figures still apply to last year. The new notice comes after you file last year's return, which for most people is due April 30: [CRA aims to send it](https://www.canada.ca/en/revenue-agency/services/forms-publications/tax-packages-years/general-income-tax-benefit-package/5000-g.html) within two weeks of filing online, or twelve weeks on paper. The RRSP or Group RRSP card then says **Your own room, from your notice of assessment**. Without these figures it says **Work out your own room from your notice of assessment**.

Tandem never works out your pension adjustment. Enter it from your T4.

Contributions you made but didn't deduct, such as deposits in the first 60 days of a year left off last year's return, are [unused RRSP contributions](https://www.canada.ca/en/revenue-agency/services/tax/individuals/topics/rrsps-related-plans/contributing-a-rrsp-prpp/what-unused-rrsp-prpp-contributions.html). Your notice lists them as **Unused RRSP contributions previously reported and available to deduct**. They don't lower your deduction limit, but they still use your room: CRA counts them with your new contributions when it checks for excess contributions. So take them off the **Unused room carried forward** you enter, or the year's room looks larger than it is.

Some of them may be deposits from the first 60 days of the year you're entering that Tandem already counts toward that year, as described under **RRSP** above. CRA lists those on last year's notice too, so taking them off again would count them twice. Tandem works out how much that is from your linked accounts and the figures you've typed, and the screen says how much to leave in, for example **take them off the unused room you enter, but leave in $2,000 of them: Tandem already counts that much of your deposits from the first 60 days of 2026 toward 2026.** When there's nothing to leave in, it just says to take them off.

The screen also says to enter each year's figures from the notice for the year before, and that deposits in the first 60 days of a year count toward last year's room from its figures while it lasts, and the rest toward this year's. Enter the figures as they are on the notice: each deposit is counted once, against one year.

### TFSA

Enter **TFSA room on January 1, 2026** from CRA My Account. Tandem carries it forward each year: each new year adds that year's dollar limit and gives back last year's withdrawals, and your contributions use it up. The card says **Includes room carried forward from CRA's figure**. Without it, the card uses only the year's dollar limit and says **Add your room from CRA to include unused room from earlier years**.

### FHSA

FHSA room starts only in the year you open your first FHSA. Enter **Year you opened your first FHSA**, so a year you opened it without paying in still counts. Without it, Tandem works out FHSA room from the first year your linked account has any transactions or you entered a CRA figure, whichever is earlier. An opening year you enter that's later than those is ignored. Years before the account was opened show no room, and room never starts before 2023: $8,000 a year plus up to $8,000 unused from the year before, never more than $40,000 less what you've put in so far. Putting in more than a year's room is an excess, and it takes that much room away from the next year: $13,000 against $8,000 leaves $3,000 for the year after. Withdrawals don't give room back. After the year of the account's 15th anniversary or, with your birth year entered, the year you turn 71, the card shows no room and says **No new room: an FHSA's participation period ends with the year of its 15th anniversary or the year you turn 71.**

You can also enter CRA's figure: **FHSA participation room for 2026** from CRA My Account. The card says **Includes up to $8,000 carried forward, within the $40,000 lifetime limit**. A figure below $8,000 means that's all that's left of your $40,000, and Tandem keeps to it in later years.

Tandem only knows what you put in from your linked account. If earlier contributions aren't there, also enter **FHSA contributions and RRSP transfers before 2026**: everything that went into your FHSAs in earlier years, including transfers from an RRSP. Tandem counts it toward the $40,000 lifetime limit, so later years don't show more room than you have left. You can enter it with or without CRA's room figure.

Tap **Use the yearly limits instead** to clear the figures you entered and go back to the yearly limits.

## Plan limits and allowances

Limits come from each country's published figures, built into Tandem. If a rule changes before Tandem is updated, enter the new limit yourself:

1. Tap **Advanced** on the Retirement and savings page to open **Plan limits**.
2. Pick **This year** or **Next year**. Each plan uses its own year: in February 2027, **This year** is still FY 2026–27 for an Australian plan.
3. Each plan has a field such as **IRA limit for 2026** or **Super (concessional) limit for FY 2026–27**, with the plan year's dates below it. The hint shows the figure Tandem would use: **Published: $7,500**, or **Last known: $7,500 (not published yet)**.
4. Enter a whole amount, or leave it blank to use the published one.
5. Tap **Save limits**.

A limit you enter replaces the whole limit for that year, including catch-up, carried-forward room and room from CRA. The card says **Using the limit you entered for 2026.** Plans that share room don't get their own field, unless the plan they share with isn't set up. For plans with no published limit, the hint says **No published limit. Enter yours.**

### UK annual allowance

With a **Workplace pension** or **SIPP**, **Plan limits** also asks about your annual allowance for the current tax year. The pension card links here with **Tapered allowance, MPAA or relief at source? Set them under Advanced**.

- **Threshold income** and **Adjusted income**: when threshold income is over £200,000 and adjusted income over £260,000, the allowance drops £1 for every £2 over, down to £10,000. Both apply only to the tax year they're for.
- **Money purchase annual allowance**: pick **Applies to me** once you've taken pension money flexibly. From that tax year on, your allowance is no more than the MPAA, £10,000.
- **How your workplace pension gives tax relief**: **Net pay** or **Relief at source**.
- **Tax relief comes from**: the payees whose deposits into your SIPP or workplace pension accounts are relief your provider claims from HMRC. Tandem lists the payees of money paid into those accounts from outside your budget, sorted by name. Until you pick relief payees and save, it picks payees whose name contains "HMRC" or "tax relief", and your cards and savings rate use that guess. You can change or clear it. With none picked, no deposit is relief. Without any deposits yet, it says **No payees have paid into your linked pension accounts yet.**
- **Your provider adds tax relief**: **When HMRC pays it** (the default) or **Straight away**, for a provider that adds relief with each payment. This sets the tax year relief deposits count in. See [What counts as a contribution](#what-counts-as-a-contribution).
- **Transfers in come from**: the payees whose deposits are pensions moved in from another scheme, such as your old provider. Empty until you pick some.

These three choices are saved once for the budget and cover every SIPP and workplace pension. Adding or removing a pension doesn't change them, and saving changes only the ones you edited. A payee is either relief or a transfer in, so picking it in one list takes it out of the other. While payments load, **Loading payees…** shows in place of the payee lists. If they can't load, Tandem says so with **Try again**, and the payee lists keep what they had. You can still change the timing.

Tandem shows the result as **Your annual allowance for FY 2026–27**. The card then says **Your allowance, from the incomes or MPAA you entered**. With relief at source (always, for a SIPP), the card says what you'd pay to fill the rest of your allowance and how much your provider claims back as basic-rate relief. For a SIPP, £80 you pay in shows as £100 used straight away. A workplace pension's relief counts when it arrives, in the tax year of the payment it's for. See [What counts as a contribution](#what-counts-as-a-contribution). With net pay, it says contributions come from your pay before tax. When a SIPP shares the card of a net-pay workplace pension, the card says both, with **Your SIPP uses relief at source** for what you'd pay into the SIPP.

### Unused super cap

With **Super (concessional)**, **Plan limits** also asks for the **Unused concessional cap carried forward into FY 2026–27**. myGov shows it when your total super balance was under $500,000 on June 30 of the year before. Unused cap from 2018–19 onward can be carried forward for up to five years. Leave it blank if you can't carry any forward. The figure applies to that financial year only. The card says **Includes unused cap carried forward, from myGov**, or **Add unused cap carried forward from myGov** without it. Tandem ignores it when your [total super balance](#total-super-balance) is $500,000 or more.

### Total super balance in Plan limits

With either super plan, **Plan limits** also asks for your **Total super balance on 30 June 2026** for the current financial year. It's optional: leave it blank to use the balance Tandem works out from your linked accounts. A figure you enter, such as the one myGov shows, wins over that and applies to that financial year only. The cards then say **Using the total super balance you entered for 30 June 2026**. Enter it when your linked accounts don't go back to that date, or when you have super Tandem doesn't see.

### Deduction claim

With either super plan, **Plan limits** also asks for **Personal contributions you'll claim as a tax deduction (notice of intent)**, with one field for last financial year and one for this one, such as FY 2025–26 and FY 2026–27. You usually give your fund a notice of intent after the year ends, so last year's field stays open until the next year starts. Enter the total of the notices for that year's contributions. It can be part of what you paid in. Leave a field blank for no claim.

Tandem counts the claim toward the concessional cap and takes it off the non-concessional cap, up to your personal contributions that year across every account linked to a super plan. Each year keeps its own figure: entering one year never changes another. The cards then say how much of your personal contributions count as concessional.

## Public pensions

Government pensions are income to expect later, not money you hold, so they aren't added to your savings. They count as income in the [retirement simulation](#will-your-money-last).

On the Retirement and savings page, tap **Public pensions** (**Add your Social Security, CPP, OAS or EPS estimate**). The list shows the pensions for the countries you picked in setup:

- **Social Security** (United States): start at 62, your full retirement age or 70. With your birth year, the middle age is your full retirement age rounded up to a whole year: 65 if born in 1937 or earlier, 66 if born from 1938 to 1954, and 67 if born from 1955. Without one, it's 67. Find it in your Social Security Statement at ssa.gov/myaccount.
- **CPP** (Canada): start at 60, 65 or 70. Find it in your Statement of Contributions in My Service Canada Account.
- **QPP** (Canada, for work in Québec): start at 60, 65 or 72. Find it in your Statement of Participation at Retraite Québec.
- **OAS** (Canada, based on years lived in Canada): start at 65 or 70. Find it in your OAS estimate in My Service Canada Account.
- **EPS pension** (India, after 10 years of service): start at 50, 58 or 60. Find it in your EPFO passbook and the EPS pension formula at epfindia.gov.in.
- **State Pension** (United Kingdom): start at 66, 67 or 68. With your birth year, Tandem starts from your State Pension age and only offers that age or later: 66 if born before 1960, 67 if born from 1960 to 1976, and 68 if born from 1977. People born from 6 April 1960 to 5 March 1961 reach it at 66 and some months, and those born from 6 April 1977 to 5 April 1978 at 67 and some months, so for 1960 and 1977 Tandem uses the later age and the card says you may reach it some months sooner. The card shows the full new State Pension for the tax year, £241.30 a week for 2026–27 and £250.70 for 2027–28, switching on 6 April. Enter your **Qualifying years on your record** to fill in a rough monthly amount: a 35th of the full rate for each year, up to 35, and nothing under 10. Your forecast at gov.uk/check-state-pension is more exact.
- **Age Pension** (Australia): from 67. The card shows the full rate a fortnight with the Pension and Energy Supplements, $1,237.70 single or $933.00 each for a couple from September 20, 2026. Tap **Use the single rate** or **Use the couple rate** to fill in the monthly amount. Your own rate depends on the income and assets tests. Find it in your Centrelink online account through myGov.
- **Gesetzliche Rente** (Germany): start at 63 or 67. Find it in your Renteninformation from the Deutsche Rentenversicherung.
- **AOW** (Netherlands): from 67. Find it in Mijn SVB at svb.nl.
- **State pension** (other European Union countries): enter the age it **Starts at age**, then the monthly amount from your national pension agency's latest statement, in your budget's currency. Until you enter the age, **Enter the age it starts at to save this estimate.** shows and **Save estimates** stays off. The age must be from 55 to 80, the range EU state pensions can start in, from early retirement after a long career to the latest deferral. Otherwise **Enter a start age from 55 to 80.** shows and the estimate can't be saved.

For each one:

1. Pick when it starts, such as **Start at 67**.
2. Enter the **Monthly estimate at 67** from your latest statement, in that country's currency. Type the decimal point to enter dollars and cents, such as 2500.50.
3. Tap **Save estimates**. Leave a field blank to remove that estimate.

The page then lists each pension with **From age 67** and **$2,100 a month**.

Apart from the UK and Australian helpers above and the [spousal benefit](#social-security-spousal-benefit) below, Tandem never estimates a pension for you. Enter the figure from your own statement.

### Social Security spousal benefit

If your [marital status](#marital-status) is **Married filing jointly** or **Married filing separately**, the **Social Security** card also has a **Spousal benefit** section. Enter the **Spouse's monthly benefit at full retirement age** from their Social Security Statement, and optionally the **Spouse's birth year**. With a birth year, the card shows their full retirement age, so you can check you entered the amount for that age.

Tandem then shows what you can expect at the start age you picked, following the SSA's rules:

- **Your own benefit**: the amount you entered. It's always paid first.
- **Spousal part**: half your spouse's benefit at full retirement age, less your own benefit at your full retirement age, less any delayed credits you earn by starting your own benefit later. If your own is already at least half of theirs, nothing is added.
- **Expected a month at 62**: the two added together. This is what the page lists and what the [retirement simulation](#will-your-money-last) uses.

A line under the amounts explains the result:

- Starting before your full retirement age reduces the spousal part by 25/36 of 1% for each of the first 36 months early and 5/12 of 1% for each month beyond. At 62 with a full retirement age of 67, you get 32.5% of your spouse's benefit instead of 50%.
- Waiting past your full retirement age raises your own benefit, but not the spousal part, and the delayed credits are taken off the spousal part. Together you get the larger of your own benefit and half your spouse's. For example, with $800 of your own at a full retirement age of 67 and a spouse's $2,400, starting at 70 gives $992 of your own and $208 spousal: $1,200 in all, as at 67.

Your full retirement age comes from the birth year you entered in setup: 65 if born in 1937 or earlier, 65 and 2 to 10 months if born from 1938 to 1942, 66 if born from 1943 to 1954, 66 and 2 to 10 months if born from 1955 to 1959, and 67 if born from 1960. Without a birth year, Tandem uses 67. Whole start ages are used, as in the rest of the page.

The spousal part is paid only once your spouse has filed for their own benefit, which they can do from 62. If both birth years are known and your spouse is under 62 when you start, **Expected a month** is your own benefit only. A line then says the year your spouse turns 62, your age then, and about how much the spousal part adds from that year. The line isn't shown when the spousal part adds nothing. Because it starts at that later age, it's reduced less, or not at all once you've reached your full retirement age. The [retirement simulation](#will-your-money-last) adds it from that age. The retirement page then lists Social Security twice: from your start age with your own benefit, and again from the age the spousal part starts, with the new total a month. That row reads, for example, **From age 65, with the spousal part** when it starts at 65. If you have no benefit of your own, only that second line is shown.

Survivor benefits, divorced-spouse benefits and the earnings test aren't included. See ssa.gov for those.

Your spouse's benefit and birth year are kept in this budget's encrypted planning data, never in Actual. They work without the extension sync service and, with it, sync to your other devices. Change history shows them as **spouse's Social Security benefit**.

## Will your money last?

This card runs a simulation of your savings across 2,000 possible market paths and shows how likely they are to last. All amounts are in today's money and your budget's currency.

The card needs your birth year. Without it, it says **Add your birth year in retirement setup to run the simulation.** The first time, tap **Set up** to enter your assumptions. Later, tap **Edit**.

### Assumptions

**Retirement assumptions** has these fields:

- **Retire at age**: when contributions stop and spending starts. Starts at 65, or your age if you're older. It can't be an age you've already passed: if you've retired, enter your age now.
- **Plan to age**: how long the money should last. Starts at 95. It must be after you retire, up to 120.
- **Yearly spending in retirement**: what you'll take out each year, in today's money. Required.
- **Yearly savings until you retire**: what you'll add each year until you retire. Optional.
- **Average yearly return**: the average investment return before inflation. Starts at 6%.
- **Yearly swings (standard deviation)**: how much returns vary from year to year. Starts at 12%. Higher means a wider spread of outcomes.
- **Inflation**: starts at 2.5%.

Enter rates as percentages, like 6.5. Tap **Save**. The assumptions are kept encrypted in Tandem. Nothing is written to Actual.

The simulation also uses:

- **Your savings today**: the current balances of the Actual accounts linked to your plans, converted to your budget's currency. If they add up to less than zero, such as an overdrawn account, the chart starts below zero and the shortfall is treated as a debt: it doesn't grow or shrink with the market, your yearly savings pay it off first, and spending while it's unpaid counts as running short. Interest on the debt isn't modelled.
- **Your age**: this year minus your birth year.
- **Public pensions**: each estimate counts as yearly income (12 times the monthly amount) from its start age.

If an account or pension is in a currency with no exchange rate, it's left out and the card says which currency needs a rate.

### How the simulation works

For each of 2,000 paths, Tandem steps through your life one year at a time, from your age now through your plan-to age. Retiring at 65 when you're 40 gives 25 years of saving, and a plan-to age of 95 means your savings must pay for every year up to and including the year you're 95, so they last to your 96th birthday. Within each year:

1. **Money out, at the start of the year.** From your retire-at age, it takes out your yearly spending, less any public pension that has started. If the balance would fall below zero, that path has run short at that age. The balance stays at zero.
2. **Growth.** The balance grows (or shrinks) by a random return for that year, reduced by inflation so everything stays in today's money. Returns follow a lognormal curve whose average and spread match your average return and yearly swings, so a bad year can't lose more than everything.
3. **Money in, at the end of the year.** Before your retire-at age, it adds your yearly savings and any public pension that has started. Once you've retired, a pension that pays more than your spending adds the difference. Money added this way starts growing the next year.

Because spending, savings and pensions are in today's money, they effectively rise with inflation. The random draws use a fixed seed, so the same inputs always give the same result.

The simulation doesn't model taxes, plan limits or withdrawal rules, and it uses one person's age.

### Reading the result

- **The big percentage**, such as **82% chance your savings last to age 95**: the share of paths that never ran short, including in the year you reach your plan-to age. It's green at 85% or more, amber from 60%, and red below 60%, the same bands as [At a glance](#at-a-glance).
- **Median left after age 95**: the middle path's savings once the year you reach your plan-to age is paid for. Half of paths end with more, half with less. The chart ends there, labelled **After age 95**.
- **When they run short, it's usually around age 88**: among the paths that ran short, the middle age they did. Shown only when some paths run short.
- **The chart** shows savings by age. The line is the **Median**. The darker band, **Half of paths**, holds the middle 50% of paths (25th to 75th percentile). The lighter band, **8 in 10 paths**, holds the middle 80% (10th to 90th percentile).
- **Touch and drag the chart** to see one age: **Age 70**, the median there, and **Likely between $X and $Y**, the 10th to 90th percentile range. The last point reads **After age 95**.

Below the chart, a line repeats your return, swings and inflation assumptions.

## Moving countries

Tap **Moving countries** on the Retirement and savings page for a checklist of what to look at when you move. See [Moving countries](residence.md#moving-countries).
