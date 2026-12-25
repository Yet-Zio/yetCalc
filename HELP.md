# Help

## General

1. How to turn off vibrations/haptic feedback?

    Go to Settings > General > Turn the switch off for disabling Haptic Feedback

2. How do I move my settings to another device?

    Go to Settings > Backup and restore > Save to a file, and open that file on the other device with Load from a file.
    Your calculations are only saved if you turn on Include history. The file is not encrypted.
    When you load a file, your settings are replaced. Its calculations are added to your history and nothing is removed.

## Calculator

1. How do I access Scientific mode?

    In Portrait mode, just toggle the arrow to view scientific mode.
    In Landscape mode, the default is scientific view.

2. Some constants/values do not work or yield to 0?

    This happens when precision setting is low, some constants are so small that the current precision setting can't handle it. This does yield to 0.

    To fix this, Go to Settings -> Select Precision and change to either a higher one like 1e-60 or 1e-99.

3. What is Almost Int Rounding?

    Actually this is a feature of mXparser library and enabled by default, as explained from its docs:

        'Almost Integer Rounding – a number is rounded to the nearest integer if it is close enough to an integer. This is a fairly quick procedure, but you lose the ability to work with small numbers.'
    
    Normally this doesn't cause much issues for calculations, but if you are working with really small numbers you can toggle this setting from our app.
    
4. Are results exact? What is Canonical Rounding?

    Since 2.1.0, calculations with + - * / % !, brackets and whole powers are exact: 0.1+0.2 is 0.3, 70% is 0.7 and 2^64 is
    18446744073709551616. Results that never end or have more than 25 digits, like 1/3, are shown with 16 digits, but the app keeps
    calculating with the exact value: 1/3 = and then *3 gives 1.

    Functions, constants and roots, like sin or pi, are calculated by mXparser with about 16 digits. The settings Precision, Almost
    Integer Rounding and Canonical Rounding only affect these. Canonical Rounding can fix small rounding errors, but may turn very
    small results into 0, so it is disabled by default. This is a setting taken directly from mXparser:
    [mXparser](https://mathparser.org/)

5. How do percentages work?

   Like on most calculators, a percentage after + or - is taken of everything before it: 200-10% is 180 and 100+10%+5 is 115.
   In all other cases it is a part of 1: 200*10% is 20 and 150/3% is 5000.

   In versions before 2.1.0 percentages were always a part of 1, so 200-10% was 199.9. If you prefer that, go to
   Settings > Calculator > turn on Strict Percentages.

6. Can I change the size of the text?

   Yes, go to Settings > Calculator > Text Size. It changes the calculation and the result, also in Programmer mode. The keys always
   fill the screen, and long calculations get smaller to fit.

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

## Converter

1. Does the converter require an Internet connections?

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

9. How long are a month and a year?

    A year has 365 days and a month is a twelfth of a year, about 30.42 days.

10. Can I see an amount in several currencies at once?

    Yes. Scroll down to More currencies and tap Add. The list shows the amount from the first field in every currency you added. Tap a currency to copy its amount, or ✕ to remove it.

11. Can I add my own units?

    Yes, in every group except currency. Tap a unit to open the list, then Add your own unit. Enter a name and its size in a unit that already exists, for example 1 smoot = 1.7018 metres.
    Your units are at the top of the list, where you can also edit or delete them.

12. Can I convert cups of flour to grams?

    Yes, in the Ingredients group. Tap the ingredient to choose another one, then enter the volume or the weight.
    The densities are averages. How tightly something is packed makes a difference, so you can change the density of each ingredient.

## Programmer

(no issue encountered thus far)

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
    
5. Why did you create this? There's already so many good calculators.
    
    Well, there are actually. But maybe most of them are not open source or provide a necessary feature.
    Or one might provide a feature the other doesn't.
    
    Just so you know, this is going to be long...:)
    
    To be honest, I had Google's Calculator by default on my phone. It's pretty good but not that great either.
    It doesn't provide progressive calculations(on scientific mode), more scientific functions, constants and features. It's like a simple enough calculator and don't tell me Google can't make a better calculator than       that, oh wait took them years to add a screen recording feature in Android, can't create their own terminal emulator, well there's Termux, so why need anyway right. Aha, back to the point.
    Either way the UI is pretty great tho, that's what yetCalc's design is based on.
    
    Very well, why didn't I use some other vendor's calculator, like Samsung or Xiaomi. Yea Samsung's Calculator is pretty good and Xiaomi's one is even better. Samsung's one provides progressive calculations, simple        and scientific features, history, a good converter etc. But it suffers from the same things Google's does, more effort has not been put into adding more scientific features like more functions, constants. As a     
    company they could have added a graphing, programmer modes as well. Well, its not my calculator right?
    
    Talking about Xiaomi's, this one's a pretty good one too, provides even more converters. But on the other side, the same mistake to not add more scientific features. Just look at this [calculator](https://play.google.com/store/apps/details?id=cz.hipercalc) and see how many features it contains, even has a pro version or look at this [one](https://play.google.com/store/apps/details?id=org.mathparser.scalar.lite&pcampaignid=MKT-Other-global-all-co-prtnr-py-PartBadge-Mar2515-1). Now that's what I call a good calculator, it might not have everything but         atleast some effort is put into it. You can argue it doesn't have a user/beginner-friendly UI for someone coming from a different calculator, and that's a valid point too.
    
    Now if you want to look at a good calculator which is user-friendly and provides a ton of features, look at Microsoft's new [Windows Calculator](https://apps.microsoft.com/store/detail/windows-calculator/9WZDNCRFHVN5). It even has date calculation and graphing, some which I didn't even add to yetCalc(at the time of writing). It's even open source on [github](https://github.com/Microsoft/calculator)
    
    In the end, I created this because I needed a calculator with a simple UI like Google's one with features that are usually and should be provided, more features that are typically not on Android or others. It didn't     become so simple or advanced but it was worth it. It's free, it's open source and it's yet another calculator.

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
