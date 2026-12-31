# Help

## General

1. How to turn off vibrations/haptic feedback?

    Go to Settings > General > Turn the switch off for disabling Haptic Feedback

2. How do I move my settings to another device?

    Go to Settings > Backup and restore > Save to a file, and open that file on the other device with Load from a file.
    Your calculations are only saved if you turn on Include history. The file is not encrypted.
    When you load a file, your settings are replaced. Its calculations are added to your history and nothing is removed.

3. How do I get themes that others made?

    Go to Settings > Appearance > Community themes. You can search and sort the list and install a theme with one tap. To share your own theme, export it
    and add it to [yetCalc-themes](https://github.com/Yet-Zio/yetCalc-themes) with a pull request.

4. When does yetCalc use the internet?

    Only for these four things, and only when you use them:

    1. Currency conversions
    2. The list of community themes, and themes you install from it (GitHub)
    3. The list of extensions, and extensions you install from it (GitHub)
    4. Downloading an AI model, if you choose one (Hugging Face)

    There are no accounts, no ads and no statistics about you. Like with any website, these services can see your IP address.

## Calculator

1. How do I access Scientific mode?

    In Portrait mode, just toggle the arrow to view scientific mode.
    In Landscape mode, the default is scientific view.

2. How many digits do results have? What does Precision do?

    Calculations with + - * / % !, brackets and whole powers are exact: 0.1+0.2 is 0.3, 70% is 0.7 and 2^64 is 18446744073709551616.
    Results that never end, like 1/3, are shown with 16 digits, but the app keeps calculating with the exact value: 1/3 = and then *3 gives 1.

    Everything else, like sin, pi or roots, is calculated with as many digits as you want. Go to Settings > Calculator > Precision and choose
    between 10 and 300 digits. More digits take longer, 16 are enough for nearly everything.

3. Can yetCalc solve equations?

    Yes. Type an equation like x^2-5x+6=0 and all solutions appear above it. Tap them to see one per line, to copy one or to continue with it.
    The = for equations is in the function mode 10TH, or hold the = key. The ; between several equations is there as well, or hold the , key.

    1. Several equations with several letters: x+y=10; x-y=2
    2. For one letter of a formula: solve(a*x+b=c, x)
    3. Inequalities: x^2<9
    4. When there are too many solutions to show all, like for sin(x)=0, the app says so and shows the ones close to 0.

    The other way around, factor(x^2-4), expand((x+1)^3) and simplify(x^2/x) change a formula, ∂(x^3, x) is its derivative and ∫(x^2, x)
    an integral without limits.

4. Can I use more than one variable?

    Yes, all letters except e and i can be variables. Choose one from the list next to x. A calculation with letters that have no value shows
    the shortest form: 2a+3a is 5a.

5. How do percentages work?

   Like on most calculators, a percentage after + or - is taken of everything before it: 200-10% is 180 and 100+10%+5 is 115.
   In all other cases it is a part of 1: 200*10% is 20 and 150/3% is 5000.

   In versions before 2.1.0 percentages were always a part of 1, so 200-10% was 199.9. If you prefer that, go to
   Settings > Calculator > turn on Strict Percentages.

6. Can I change the size of the text?

   Yes, go to Settings > Calculator > Text Size. It changes the calculation and the result. Programmer mode has its own
   setting in Settings > Programmer > Text Size. The keys always fill the screen, and long calculations get smaller to fit.

7. How do I stop results from showing up like 1.0E20 or 1.0E-7?

    This is scientific notation. It is used for numbers with more than 15 digits before the point, unless the full number is just as short,
    and for numbers below 0.000001. If you'd rather always see the full number, go to
    Settings > Calculator > turn on Disable Scientific Notation. 1.0E20 will then be shown as 100000000000000000000 and 1.0E-7 as 0.0000001.

8. Why does typing a number after = start a new calculation?

    Like on most calculators, = finishes the calculation. Type an operator like + to continue with the result, or a number to start over.
    If you want numbers to be added to the end of the result instead, go to Settings > Calculator > turn on Continue Typing After Result.

9. Is my calculation lost when I switch to another mode?

    No, unfinished calculations in Calculator and Programmer mode are still there when you come back, even after closing the app.

10. How do I delete single entries from the history?

    Swipe an entry to the side, or long press it to select one or more entries and then tap the delete button. You can undo this for a few seconds.

11. What is the small fraction above the result?

    After =, an exact decimal result is also shown as a fraction, like 3/4 for 0.75. Long fractions are left out. You can turn this off in
    Settings > Calculator > Show Fractions.

12. Do I have to type × in 4(5) or 2pi?

    No, 4(5), (2)(3), 2pi and 2sin(30) work without it. It counts as a normal ×, so 6/2(3) is 9.

13. What are the function modes from 1ST to 17TH?

    They change what the function keys do. The list tells what each mode is for, for example 6TH for derivatives and integrals, 10TH for
    equations and 13TH for statistics. While you type a function, the line above shows which values it needs.

14. Why is -2^2 now -4?

    Since 2.2.0 the power comes first, as in written maths, so -2^2 means -(2^2). Type (-2)^2 for 4. When you continue a negative result with
    ^2 or !, the app adds the brackets for you.

15. What does the ± key do?

    It changes the sign of the number before the cursor, or of the result after =. 5 becomes -5, 3+5 becomes 3-5 and 3*5 becomes 3*-5.
    Press it again to change it back. It also works for brackets and functions, like -(1+2) or -sin(30).

## Converter

1. Does the converter require an Internet connection?

    An internet connection is only required for currency conversions and nothing else. All other conversions should work fine without it.
    You can even remove the currency feature if you don't need it from Settings.

2. Currency conversion takes longer than others?

    Only the first time. The rates of a currency are loaded from [fawazahmed0/currency-api](https://github.com/fawazahmed0/currency-api) when you first convert from it, so this depends upon your internet connection speed. After that they are kept until you leave the currency converter.

3. Does the converter remember the last group and units I used?

    In older version of yetCalc, this didn't used to be the case but now yetCalc will remember the last unit and group.
    You can enable/disable this feature from Settings > Unit Converter > Recently Used Group and Recently Used Units

4. Is there a limit to the unit you can type?

    Currently we haven't encountered such a thing.

5. I have an issue where there is 'no result/I can't type in the text input' especially on currency conversion tab.

    This is a very rare issue that is encountered on some devices although everything works fine on other devices running the same Android version, updates, etc.

    Currently there isn't a solution to this.

6. What happens if the currency rates service is down?

    yetCalc tries more than one source, in this order:

    1. [fawazahmed0/currency-api](https://github.com/fawazahmed0/exchange-api) through jsDelivr
    2. The same rates from its Cloudflare Pages mirror (currency-api.pages.dev)
    3. [allratestoday.com](https://allratestoday.com), which only covers around 30 major currencies

    The next source is only contacted if the previous one fails. If all of them fail, no result is shown, so check your connection and try again later.

7. What is sent when I convert currencies?

    Only the currency you are converting from and the date (if you picked one) are part of the request. The amount you type never leaves your device, the conversion itself is done in the app.
    Like with any website, the service can see your IP address.

8. Why is there no result for the date I picked?

    The rate sources don't have data for every date, especially older ones. Try a more recent date.

9. Why is 1 month 30.42 days in the Time group?

    Months have different lengths, so the converter uses an average: a year of 365 days divided by 12. For the exact time between two dates,
    use Date & time mode.

10. Can I see an amount in several currencies at once?

    Yes. Scroll down to More currencies and tap Add. The list shows the amount from the first field in every currency you added. Tap a currency to copy its amount, or ✕ to remove it.

11. Can I add my own units?

    Yes, in every group except currency. Tap a unit to open the list, then Add your own unit. Enter a name and its size in a unit that already exists, for example 1 smoot = 1.7018 metres.
    Your units are at the top of the list, where you can also edit or delete them.

12. Can I convert cups of flour to grams?

    Yes, in the Ingredients group. Tap the ingredient to choose another one, then enter the volume or the weight.
    The densities are averages. How tightly something is packed makes a difference, so you can change the density of each ingredient.

## Programmer

1. Does Programmer mode have a history?

    Yes, tap the clock next to the settings button. It is separate from the history of the calculator, and every entry shows its number system.

2. What happens when I tap an entry of another number system?

    If nothing is typed yet, the app switches to the number system of the entry. If you already started a calculation, the numbers of the
    entry are converted to the number system you are using: FF from HEX is added as 255 in DEC.

## Date & time

1. What can I do in Date & time mode?

    Get the time between two dates, calculate an age and the days until the next birthday, or add and subtract years, months and days from a date.
    Playback shows how long a video or audio takes at another speed.

2. How do I compare or convert times in different time zones?

    Open Time zones. Every place has a hand on the clock: the upper half is day, the lower half is night.
    Swipe the map or the hours of a place to change the time, or tap a place to enter a time there. Now goes back to the current time.
    Add place finds cities by name, country or time zone. The menu of a place has Remove and Use as my place.

3. My town is not in the list of places

    The list has about 2200 larger cities, so that it works without internet. Pick a larger city in the same time zone.

4. Are the time zones up to date?

    The rules, for example for daylight saving time, come from your device and are updated with it. Names and coordinates are from
    [Natural Earth](https://www.naturalearthdata.com/), and which zone a city is in from the [tz database](https://www.iana.org/time-zones).

## Graphing

1. What can I draw?

    Type an expression into a line and it is drawn at once. The options (the button with the sliders) > Examples have one of each kind.

    1. Functions: x^2-4, y=sin(x) or f(x)=x^3, which can be used in other lines, like f(x+1)
    2. Equations: x^2+y^2=25 or x=y^2
    3. Inequalities: y>x or x^2+y^2<9
    4. Polar and parametric curves: r=3cos(5θ) and (3cos(t),2sin(t))
    5. Points: (1,2),(2,3),(3,5)
    6. Only a part of a curve: x^2{x>0}

2. How do I get sliders?

    Use a letter that has no value, like a*x^2. A slider for a appears below the line. Tap its number to change the limits, or the arrow to
    let it move on its own. A line like a=5 gives the letter a fixed value.

3. How do I read values from a curve?

    Tap the curve and drag the point along it. It shows the coordinates and the slope, and stops at zeros, turning points and intersections.
    The three dots next to a line have more: Analyze, Table, the derivative and an antiderivative. For points, the app can find a curve that fits.

4. How do I zoom?

    With two fingers, a double tap or the buttons + and -. The third button shows the interesting part of all curves. To stretch only one axis,
    turn off Same scale for both axes in the options.

5. Are my graphs saved?

    The current graph is still there when you come back. You can keep more of them in the options > My graphs. They are part of a backup.

## Tools

1. What are tools?

    Small calculators with fields, for example for a tip, a loan or fuel. Open Tools from the list of modes and choose a template, or write what you want
    to know, like Jacket for $80, now 25% off. While you type, the tools that fit your words are shown. Tap Save to keep a tool with your numbers.

2. How does yetCalc understand my sentence?

    With rules: it looks for words and units it knows and puts every number into the field that fits. This works without internet and without AI. If the
    wrong field was filled, just change the number. English sentences work best, other languages depend on the translation.

3. Can I make my own tool?

    Yes, tap Make your own and write one formula per line, like Total = price*(1+tax/100). Every name that is not known becomes a field.

4. What is the AI model for?

    It is optional and not part of the app. When no tool fits your question, tap the sparkle next to it. A model can then write a formula for it, and the calculator does the
    maths. Questions without numbers work as well, like volume of a cuboid. Go to Settings > AI model to download one, or to use your own file. Everything runs on your phone, your questions never leave it.

5. Do I need a good phone for the AI model?

    Yes. The models are 400 to 650 MB large and need 4 GB of memory or more. Preparing the model once and answering can take from some seconds to minutes.
    Small models make mistakes, so look at the formula above the result. An answer that ignores one of your numbers is not shown at all.

## Extensions

1. What can extensions do?

    Add functions, constants and function keys to the calculator, tools, whole modes, units and examples for graphs. Some have their own settings.
    Go to Settings > Extensions > Browse extensions. To start the app with a mode of an extension, choose it in Settings > General > Preferred Mode.

2. Are extensions safe?

    They contain only formulas, texts and numbers, no program code. They cannot read your files, use the internet or see what you calculate. A wrong formula
    can still give a wrong result, so use extensions of people you trust for important things.

3. How do I make an extension?

    An extension is a text file. The format and examples are in [yetCalc-extensions](https://github.com/Yet-Zio/yetCalc-extensions). You can try your file
    with Add from a file.

## Other

1. Is this app free? like really? and open source too?

    Yea it is and will always be that way, here's the repo: https://github.com/Yet-Zio/yetCalc
    Or you can just go to Settings -> About -> Tap View Source Code

2. Which Android versions are supported?

    Android 9.0 and above.

3. My language is missing or a translation is wrong, how can I help?

    You can translate yetCalc on [Toolate](https://toolate.othing.xyz/engage/yetcalc/), no coding required.

4. How do I donate?

    Go to https://github.com/Yet-Zio/yetCalc/blob/main/DONATE.md
    or Settings -> Tap Donate
    takes you to the same link anyways.
    
5. Why did you create this? There are already so many good calculators.

    There are, but many of them are not open source, and each one seems to be missing something that another one has.

    I used Google's calculator for a long time. I like its simple design, and yetCalc's design is based on it. But I missed results that
    update while you type in scientific mode, and more functions and constants. The calculators from Samsung and Xiaomi add a history and
    good converters, but their scientific features are limited too.

    Other apps go much further, like [HiPER Scientific Calculator](https://play.google.com/store/apps/details?id=cz.hipercalc) and
    [Scalar](https://play.google.com/store/apps/details?id=org.mathparser.scalar.lite). They are powerful, but can be hard to get used to if
    you come from a simpler calculator. The open source [Windows Calculator](https://github.com/Microsoft/calculator) shows that an app can
    have many features and still be easy to use.

    I wanted something like that on Android: as simple as Google's calculator, but with scientific functions, a converter and a programmer
    mode. That became yetCalc. It is free, it is open source, and it is yet another calculator.

6. How do I open the app from Quick Settings?

    Edit your Quick Settings and add the yetCalc tile. It opens the app in your preferred mode.

7. How do I use the calculator above another app?

    Add the "Floating calculator" tile to your Quick Settings, or open it from Settings > General. Drag the window by its top bar, and close it with the X, the tile or its notification.

    Android only allows this with the permission "Display over other apps". yetCalc asks for it when you open the floating calculator for the first time, and uses it for nothing else.

    Some apps, like the settings of Android, hide all floating windows. The calculator is back when you leave them.

8. How do I make my own theme?

    1. Go to Settings > Appearance and choose "Save a template". The file has the colors of your current theme, and explains each of them.
    2. Open the file in a text editor, and change the name and the colors. Colors look like `#FF8800`.
    3. Choose "Import a theme" and select the file. The theme is saved in the app, and you can switch to it at any time.

    Colors that would be hard to read are made lighter or darker, so everything stays visible. To change a theme, import a file with the same name again. Your themes are part of backups. This needs Android 11 or newer.

9. Does yetCalc need the storage permission for backups and themes?

    No. Android shows its own file picker, and yetCalc can only use the file that you choose there. This works the same on old and new versions of Android.

(you can notify us if an issue is not mentioned here!)
