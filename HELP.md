# Help

## General

1. How do I turn off vibrations?

    Go to Settings > General and turn off Haptic Feedback.

2. How do I move my settings to another device?

    Go to Settings > Backup and restore > Save to a file, then open that file on the other device with Load from a file.
    You can include your calculation history in the backup.

3. Does the app need Internet access?

    No. This build has no Internet permission. Calculator, unit conversion and date/time features work offline.

## Calculator

1. What can the calculator do?

    It supports basic arithmetic, exact fractions where possible, scientific functions, constants, variables, live results and calculation history.
    The scientific keypad has nine function pages. Use the 1ST–9TH selector to switch pages.

2. What is on the scientific keypad's different pages?

    The first pages include roots, powers, factorials, trigonometric and inverse trigonometric functions, logarithms, exponentials, absolute value, and hyperbolic and inverse hyperbolic functions.
    Later pages include permutations and combinations, numerical integration and differentiation, equation solving, sums, products, averages, variance, standard deviation, and special functions such as gamma and error functions.
    Some operations insert a template with arguments to fill in. For example, integration uses `int(expr, arg, from, to)`, and equation solving uses `solve(expr, arg, from, to)`.

3. Are results exact?

    Basic arithmetic and whole powers use exact results where possible. Non-terminating or very long decimals are displayed with a limited number of digits.
    Functions, constants and roots are evaluated by mXparser with about 16 digits.

4. How do percentages work?

    A percentage after + or - is taken from the value before it: 200-10% is 180. In other expressions it is a part of 1: 200*10% is 20.
    Settings > Calculator > Strict Percentages restores the older behavior.

5. Can I change the size of the text?

    Yes. Go to Settings > Calculator > Text Size. Long calculations also shrink to fit the display.

6. How do I stop results from using scientific notation?

    Go to Settings > Calculator and turn on Disable Scientific Notation.

7. Why does typing a number after = start a new calculation?

    The equals key finishes the current calculation. Type an operator to continue with the result, or a number to start over.
    Turn on Continue Typing After Result to append numbers to the displayed result instead.

8. Is my calculation lost when I switch screens?

    No. Unfinished calculations are retained when you return to the calculator, including after closing the app.

9. How do I delete entries from history?

    Swipe an entry, or long press to select entries and tap the delete button. You can undo a deletion for a few seconds.

10. What is the fraction shown above the result?

    After =, an exact decimal result may also be shown as a fraction, such as 3/4 for 0.75. You can turn this off in Settings > Calculator > Show Fractions.

11. Do I have to type × in expressions such as 4(5) or 2pi?

    No. 4(5), (2)(3), 2pi and 2sin(30) use implicit multiplication.

## Converter

1. Does the converter work offline?

    Yes. All retained unit groups use local conversion factors and do not need a network connection.

2. Does the converter remember the last group and units I used?

    Yes. You can enable or disable this in Settings > Unit Converter > Recently Used Group and Recently Used Units.

3. Can I add my own units?

    Yes. Open a unit picker and tap Add your own unit. Enter a name and its size in an existing unit, for example 1 smoot = 1.7018 metres.
    Your own units appear at the top of the list, where you can edit or delete them.

4. Can I convert cups of flour to grams?

    Yes. Use the Ingredients group, choose an ingredient, and enter a volume or weight. Ingredient densities are averages and can be edited.

5. Why is one month 30.42 days in the Time group?

    Months have different lengths, so the converter uses the average of 365 days divided by 12. Use Date & time mode for the exact duration between two dates.

## Date & time

1. What can I do in Date & time mode?

    Calculate the time between two dates, add or subtract a duration from a date, and compare times in different time zones.

2. How do I compare times in different time zones?

    Open Time zones. Swipe the map or the hours of a place to change the time, or tap a place to enter a time there. Add place finds cities by name, country or time zone.

3. My town is not in the list of places. What can I do?

    The offline city list includes about 2,200 larger cities. Choose a larger city in the same time zone.

4. Are time-zone rules up to date?

    Time-zone rules come from Android and are updated with your device. City names and coordinates are from Natural Earth, and the zone mapping comes from the IANA time-zone database.

## Other

1. Which Android versions are supported?

    Android 9.0 and newer.

2. How do I open the app from Quick Settings?

    Edit Quick Settings and add the yeetCalc tile. It opens the app in your preferred mode.

3. How do I use the calculator above another app?

    Add the Floating calculator tile to Quick Settings, or open it from Settings > General. Android requires the Display over other apps permission for this feature.
    yeetCalc asks for that permission when you first open the floating calculator and uses it only for the floating window.

4. Where is the source code?

    The source is available at https://github.com/Yet-Zio/yetCalc. You can also open Settings > About > View Source Code.
