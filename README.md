# AutoEnchant 1.0.1 — Minecraft 1.21.4 (Fabric)
# UWAGA: PROJEKT JEST ROBIONY W 100% PRZEZ AI

Mod klienta, który automatycznie klika przedmiot **„Przebonuj przedmiot"** w GUI serwera,
dopóki wylosowana wartość bonusu **„Dodatkowe obrażenia"** nie znajdzie się w wybranym zakresie %.

## Plik do instalacji

```
/home/user/AutoEnchant-1.0.0-mc1.21.4-fabric.jar
```

## Wymagania

- Minecraft **1.21.4** + **Fabric Loader** ≥ 0.16.0
- **Fabric API** dla 1.21.4 (np. `fabric-api-0.119.4+1.21.4.jar`)
- Java 21

## Instalacja

1. Fabric Loader dla 1.21.4.
2. Do `mods/` wrzuć ten jar **oraz** Fabric API dla 1.21.4.
3. Uruchom profil Fabric 1.21.4.

## Użycie

1. **Z** w świecie → GUI konfiguracji.
2. Ustaw **Min %**, **Max %** (np. `40` i `50`) i **Opóźnienie (ms)** (100–5000).
3. **START** → zamknij GUI → otwórz GUI z przedmiotem „Przebonuj przedmiot".
4. **Włóż miecz do GUI i załosuj 1 raz ręcznie** — dopiero wtedy maszyna przejmuje klikanie.
   (Na czacie: *„Wykryto reczny roll - maszyna przejmuje sterowanie."*)
5. Dalej klika sama, aż „Dodatkowe obrażenia" wpadną w zakres.

> Dlaczego tak: wcześniej mod klikał od razu, także zanim włożyłeś miecz. Teraz do momentu
> ręcznego rolla nie wysyła żadnego kliknięcia — tylko czeka (status w GUI: *CZEKA NA RECZNY ROLL*).
> Wykrycie polega na zmianie wartości „Dodatkowe obrażenia" po START; jeśli roll wypadnie
> dokładnie ta sama liczba, kliknij jeszcze raz.

### Zatrzymanie

| Warunek | Efekt |
|---|---|
| „Dodatkowe obrażenia" w zakresie | STOP + komunikat na czacie z wartością |
| W lore pojawi się „Nie posiadasz zaczarowania przedmiotu!" | STOP + „Skonczyly sie zaczarowania! Brak zaczarowanych przedmiotow. Maszyna zatrzymana." |
| **Z** przy otwartym GUI z przedmiotem | natychmiastowy STOP |
| Zamknięcie GUI z przedmiotem | pauza (wznawia po otwarciu) |
| Brak ręcznego rolla po START | maszyna nic nie klika (czeka) |

## Jak mod czyta tooltip

Rozpoznawany tooltip (dokładnie ten z gry):

```
Przebonuj przedmiot
» Ostatnie wylosowane średnie:
» Dodatkowe obrażenia 14%

UWAGA! Klikając ten przedmiot przemienisz bonus 'DODATKOWE OBRAŻENIA' bezpowrotnie!

» Koszt: Zaczarowany przedmiot x1
» Kliknij, aby przebonować
```

- **Slot docelowy:** tooltip zawiera „Przebonuj przedmiot" / „przebonuj" / „przemienisz bonus" **i** sekcję
  „Ostatnie wylosowane…" lub linię „Dodatkowe obrażenia" lub „Kliknij, aby przebonować".
- **Sekcja wartości:** wszystko po „Ostatnie wylosowane…" (działa zarówno „bonusy", jak i „średnie")
  aż do linii „UWAGA", „Koszt", „Kliknij" lub „Nie posiadasz".
- **Sprawdzany bonus:** **wyłącznie** „Dodatkowe obrażenia" — inne bonusy w lore są ignorowane.
  Wartość to procent z tej linii (`» Dodatkowe obrażenia 14%` → `14`).
- Jeśli linii „Dodatkowe obrażenia" nie ma, mod nie ocenia zakresu i dalej klika (czeka na roll).
- Zakres pasuje, gdy wartość **lub jej wartość bezwzględna** mieści się w `[min, max]`,
  czyli `-45%` łapie się na `40–50`.
- Zakres oceniany jest po pierwszym kliknięciu (nowy roll, nie stara wartość).

## Odporność na formatowanie

- Kolory / pogrubienia / kursywa: tekst czytany jest przez `Text#getString()`, więc kody formatowania
  nie trafiają do porównań — „§aDodatkowe obrażenia" = „Dodatkowe obrażenia".
- Dodatkowo czyszczone są: literalne `§x`, twarde i wąskie spacje (NBSP itp.), znaki zerowej szerokości,
  minus typograficzny (`−`, `–`, `—`) oraz znak `%` pełnej szerokości.
- Porównania są bez polskich znaków i bez wielkości liter: „Dodatkowe obrażenia" = „dodatkowe obrazenia".

## Konfiguracja

`config/autoenchant.json`:

```json
{ "minPercent": 40.0, "maxPercent": 50.0, "delayMs": 500 }
```

## Budowanie ze źródeł

```bash
cd autoenchant-mod
./gradlew build      # wymaga JDK 21
# wynik: build/libs/autoenchant-1.0.0.jar
```

## Uwagi

- Mod jest client-side (`environment: client`), nie trzeba go instalować na serwerze.
- Klika lewym przyciskiem (PICKUP) w slot z przedmiotem.
- Automatyzacja — używaj na własną odpowiedzialność, regulamin serwera może jej zabraniać.
