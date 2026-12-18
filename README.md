# Cash Register

A multi-module Java 25 / Spring Boot 4 project that calculates change: given an amount owed and an amount tendered, it
returns the change as physical coins and notes, for six currencies and any input or output locale Java supports.

One core library drives three front ends: a Swing desktop application, a Spring Shell REPL, and a Spring MVC REST API
with an OpenAPI description and Swagger UI.

## Contents

* [Quick start](#quick-start)
* [Design highlights](#design-highlights)
* [Requirements](#requirements)
* [Building and testing](#building-and-testing)
* [Configuration](#configuration)
* [Supported currencies](#supported-currencies)
* [Locales and number parsing](#locales-and-number-parsing)
* [Modules](#modules): [`core_lib`](#core_lib), [`tango_lib`](#tango_lib),
  [`desktop_demo_app`](#desktop_demo_app), [`repl_demo_app`](#repl_demo_app), [`rest_demo_app`](#rest_demo_app)
* [JSON file formats](#json-file-formats)
* [Copyright](#copyright)

## Quick start

Needs Linux or macOS, a JDK 17 or later to run Gradle (Gradle downloads JDK 25 for its own tasks if it is missing), a
JDK 25 or later as the `java` on the `PATH` for `java -jar`, and a UTF-8 locale; see [Requirements](#requirements).

Build, and run every test except the desktop application's, which need a display:

```bash
./gradlew clean build
```

Start the REST API on `127.0.0.1:8080`; Control-C stops it:

```bash
./gradlew :rest_demo_app:bootRun
```

Then open `http://127.0.0.1:8080/swagger-ui.html`, or, from another terminal, ask for the change from $3.00 for $2.12:

```bash
curl -X POST 'http://127.0.0.1:8080/api/change?calculator=FEWEST' \
     -H 'Content-Type: application/json' \
     -d '{"currency":"USD","owedAndTenderedList":[{"owed":"2.12","tendered":"3.00"}]}'
```

The answer, 88 cents as three quarters, a dime and three pennies (the `id` differs on every run):

```json
{
  "outputLocale" : "en-US",
  "results" : [ {
    "id" : "ab34da15-55d7-413a-a85f-1aa707fdcaa8",
    "calculator" : "FEWEST",
    "owed" : "$2.12 (USD)",
    "tendered" : "$3.00 (USD)",
    "change" : "$0.88 (USD)",
    "pieces" : [ {
      "name" : "quarter",
      "value" : "$0.25 (USD)",
      "count" : 3
    }, {
      "name" : "dime",
      "value" : "$0.10 (USD)",
      "count" : 1
    }, {
      "name" : "penny",
      "value" : "$0.01 (USD)",
      "count" : 3
    } ],
    "errors" : [ ]
  } ]
}
```

Start the desktop application, which opens a file dialog on the sample inputs and shows the results in a window
(needs a display):

```bash
./gradlew :desktop_demo_app:bootRun
```

Start the REPL; at its Spring Shell prompt, enter `repl`:

```bash
./gradlew :repl_demo_app:bootJar && java -jar repl_demo_app/build/libs/repl_demo_app.jar
```

## Design highlights

* **One pipeline, many front ends.** Input translator, input parser, change calculator, results writer (`core_lib`,
  packages `com.example.cashregister.core.*`). The applications only adapt their input and output to it; the REST
  API, for example, adds no calculation of its own.
* **Money as integers.** An amount is a whole number of the currency's minor units (a `BigInteger`), never a `double`;
  each currency's number of decimals comes from ISO 4217 (JPY 0, USD 2, KWD 3). Input is parsed strictly and in the
  input locale, e.g. `1.234,56` in de-DE.
* **Fewest pieces, even where greedy fails.** Taking the largest coin that fits is wrong for TJS, which has 20 and 25
  diram coins. Pearson's canonical-set test chooses, per currency, between greedy and a precomputed remainder table.
* **The exception's type says whose fault it is.** Every project exception but `ByteLimitInputStream`'s three extends
  `CashRegisterExceptionBase`; the ones for bad input extend `InvalidInputExceptionBase`, so the REST layer answers 400
  or 500 by type alone. Each throw site has its own exception class, named after the method or the check that throws it
  (e.g. `CurrencyValue.CompareToDifferentCurrencyException`), so a test can assert the exact failure and a log names it
  without a stack trace. The cost is many small classes (about 190, most of them five lines), nested in the classes that
  throw them. A bad row fails only that row.
* **Bounded work.** Limits on input bytes, rows and the tendered value keep one input from using unbounded time or
  memory. The REST API listens on 127.0.0.1 only and rejects requests for any other host, which also stops DNS
  rebinding.
* **Layers, checked.** The core is split into packages that each use only those before it: `shared`, `money`, `config`,
  `physical`, `input`, `calc`, `output`. ArchUnit rules, run by every module's tests, hold that order, forbid package
  cycles, keep the libraries from using the applications, and require every exception but `ByteLimitInputStream`'s to
  extend the project's base.
* **Tests.** 602 JUnit tests, every line and branch covered (JaCoCo reports per module), with shared test fixtures
  (Gradle's `java-test-fixtures`).
* **Build.** Gradle 9 with a version catalog and JDK toolchains; the Javadoc is generated from the delomboked source,
  so Lombok's generated methods are documented too.

## Requirements

* Linux or macOS. The project is built and tested on Linux (Debian, arm64) and macOS (27.2, Apple silicon); Windows is
  not supported, but will likely work with its UTF-8 setting turned on (see the next item).
* A UTF-8 locale, e.g. `LANG=en_US.UTF-8` or `LANG=C.UTF-8`. The applications read and write text that is not plain
  ASCII, such as currency symbols, always as UTF-8, so they refuse to start, saying why, under any other encoding (for
  example under `LANG=C`). Input files and request bodies must be UTF-8 too: bytes that are not valid UTF-8, e.g. an
  ISO 8859-1 `é`, or the byte order mark of a UTF-16 file that has one, are rejected as invalid input rather than read
  as `�` (a UTF-16 file without a mark whose text is plain ASCII is read, and fails when its text is parsed: a JSON
  file as a whole, a Tango file line by line); a leading UTF-8 byte order mark, which some editors write, is skipped.
  * On Linux, `locale charmap` must print `UTF-8`; an unset locale means plain ASCII there.
  * On macOS, the JDK treats an unset locale as UTF-8, although `locale charmap` then prints `US-ASCII`; only an
    explicitly set non-UTF-8 locale, such as `LANG=C`, fails.
  * On Windows (not supported), `LANG` has no effect. Turn on the system locale setting "Use Unicode UTF-8 for
    worldwide language support" and restart. Use `gradlew.bat` in place of `./gradlew`.
* A JDK, version 17 or later, to run Gradle. Gradle builds, tests and runs the project with JDK 25; if JDK 25 is not
  installed, Gradle downloads it. `java -jar` uses the `java` on the `PATH` instead, which must be JDK 25 or later: the
  jars target JDK 25, so an older `java` fails with `UnsupportedClassVersionError`.
* An internet connection, with access to `services.gradle.org` (the Gradle wrapper downloads Gradle from it, through a
  redirect to `github.com`), Maven Central and the Gradle Plugin Portal (and, if JDK 25 must be downloaded, the Foojay
  JDK service and the JDK vendor's download host).
* A display, for `desktop_demo_app` only. Its tests are off by default for that reason; turn them on with the Gradle
  project property `desktop_demo_app_tests`, e.g. `./gradlew build -Pdesktop_demo_app_tests`.

## Building and testing

`./gradlew clean build`, as in [Quick start](#quick-start), runs every test except the `desktop_demo_app` tests,
which need a display. To include them:

```bash
./gradlew clean build -Pdesktop_demo_app_tests
```

The test coverage report for each module is written to `<module>/build/reports/jacoco/test/html/index.html`; for
`desktop_demo_app` only when its tests run.

To generate the API documentation, run `./gradlew javadoc`. It documents the delomboked source, i.e. the source with
Lombok's annotations expanded into plain Java, so the generated getters and builders appear in it too. The
documentation for each module is written to `<module>/build/docs/javadoc/index.html`.

## Configuration

Two properties files hold the settings: `cash_register.properties`, in the resources of `core_lib`, for the whole
project, and `tango.properties`, in the resources of `tango_lib`, for the Tango calculator. Every application reads
them from its classpath.

### `cash_register.properties`

The file explains each setting, with examples; in short:

| Property | Default | What it sets |
|---|---|---|
| `cashregister.currency` | `USD` | The currency where the input names none: Tango input files, JSON input without `currency`, and the REPL's starting value. |
| `cashregister.input-locale` | `en-US` | How amounts are read where the input names no locale, e.g. `2.13` in `en-US`, `2,13` in `de-DE`. For Tango input, a locale whose decimal separator is not a comma. |
| `cashregister.output-locale` | `en-US` | How amounts are written, e.g. `$0.88 (USD)` in `en-US`. |
| `cashregister.max-tendered-units` | `10000000` | The largest tendered value, in minor units: $100,000.00 in USD. A larger one fails its row. |
| `cashregister.max-input-bytes` | `1048576` | The largest input, 1 MiB. A larger one is rejected as a whole. |
| `cashregister.max-input-rows` | `10000` | The most rows in one input. More are rejected as a whole. |

These limits keep a single input from using unbounded time or memory; in addition, a single owed or tendered value may
be at most 100 characters long.

The limits bound a whole input, not just one row. The slowest calculator is `RANDOM` (also used by `TANGO` for some
rows). On the arm64 Linux machine the project is built on, a maximum-size REST request, 10,000 rows each with the
largest default tendered value, takes about 0.3 to 0.5 seconds with `RANDOM`, depending on the currency (about 1 second
for the first request after startup); `FEWEST` takes about 0.2 seconds and `MOST` under 0.1. Raising the limits raises
this bound in proportion.

<a id="tangoproperties"></a>

### `tango.properties`

| Property | Default | What it sets |
|---|---|---|
| `cashregister.tango.random-change-divisor` | `3` | When the owed value in minor units is divisible by it, the Tango calculator gives a random mix of pieces instead of the fewest: owed 1.50 USD, 150 cents, gets random change. |

### Overrides

Any of these properties can be overridden by a JVM system property of the same name. The `bootRun` tasks of
`desktop_demo_app` and `rest_demo_app` pass on only system properties whose names start with `cashregister.`;
`repl_demo_app` runs as a jar, which takes them as `-D` options before `-jar`. For example:

```bash
./gradlew :desktop_demo_app:bootRun -Dcashregister.currency=EUR
```

```bash
java -Dcashregister.currency=EUR -jar repl_demo_app/build/libs/repl_demo_app.jar
```

The properties files and any system property overrides are read once, at startup.

The Spring components `com.example.cashregister.core.config.CashRegisterProperties` and
`com.example.cashregister.tango.TangoProperties` hold the settings and have setters, which change the settings of that
running application only; they do not set system properties. For example:

```java
@Component
class EuroInFrance {
    private final CashRegisterProperties cashRegisterProperties;

    EuroInFrance(final CashRegisterProperties cashRegisterProperties) {
        this.cashRegisterProperties = cashRegisterProperties;
    }

    void use() {
        this.cashRegisterProperties.setCurrencyCode("EUR");
        this.cashRegisterProperties.setInputLocaleLanguageTag("fr-FR");
        this.cashRegisterProperties.setOutputLocaleLanguageTag("fr-FR");
    }
}
```

## Supported currencies

Six currencies are supported, each chosen for an edge case of change calculation:

* **USD (United States Dollar)**: the reference currency, and the most traded currency in the world.
* **EUR (Euro)**: a simple alternative to USD, and the second most traded currency in the world.
* **JPY (Japanese Yen)**: no decimals, while USD and EUR have 2.
* **KWD (Kuwaiti Dinar)**: 3 decimals.
* **FJD (Fijian Dollar)**: divided into cents (FJD0.01), but its smallest coin is the 5-cent piece (FJD0.05), so
  validation checks that each value can be paid in the coins that exist.
* **TJS (Tajikistani Somoni)**: has both a 20-diram and a 25-diram coin, which makes it one of the few current
  currencies with a *non-canonical* set of coins: always taking the largest piece that fits does not always give the
  fewest pieces. For 40 dirams, largest-first gives 25 + 10 + 5 (3 pieces), while the fewest is 20 + 20 (2 pieces).

Each currency's coins and notes are configured in a JSON file in the `core_lib` resources, under
`com/example/cashregister/core/physical/physical_sets`. For example, `USD.json`:

```json
{
  "currency" : "USD",
  "pieces" : [ {
    "name" : "one hundred-dollar bill",
    "unitValue" : 10000
  }, {
    "name" : "fifty-dollar bill",
    "unitValue" : 5000
  }, {
    "name" : "twenty-dollar bill",
    "unitValue" : 2000
  }, {
    "name" : "ten-dollar bill",
    "unitValue" : 1000
  }, {
    "name" : "five-dollar bill",
    "unitValue" : 500
  }, {
    "name" : "dollar bill",
    "unitValue" : 100
  }, {
    "name" : "quarter",
    "unitValue" : 25
  }, {
    "name" : "dime",
    "unitValue" : 10
  }, {
    "name" : "nickel",
    "unitValue" : 5
  }, {
    "name" : "penny",
    "unitValue" : 1
  } ]
}
```

To add a currency, add a file like it to that directory (subdirectories are read too). `currency` is the ISO 4217
code, as Java's `Currency.getInstance(String)` accepts it. `pieces` lists the coins and notes, each with a name and a
unit value: its value in the currency's minor units, i.e. usually the amount without the decimal point. For example,
the USD penny, `$0.01 (USD)`, has a unit value of `1`, and the dollar bill, `$1.00 (USD)`, `100`. Every piece's unit
value must be a multiple of the smallest piece's, which, as for FJD, is not always the currency's minor unit.

## Locales and number parsing

The input and output locales default to `en-US`. Any IETF BCP 47 language tag that Java's
[Locale.Builder.setLanguageTag(String)](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Locale.Builder.html#setLanguageTag(java.lang.String))
accepts can be used for either. The input locale is used to parse amounts, and the output locale to write them.

The locale decides the currency symbol and where it goes, the decimal mark, and digit grouping; the currency decides
how many decimals are read and written (its ISO 4217 minor unit). For example, with the output locale en-US, 900 yen
is written `¥900 (JPY)` and 1.235 Kuwaiti dinar `KWD1.235 (KWD)`; with de-DE the latter is `1,235 KWD (KWD)`, with a
no-break space (U+00A0) before `KWD`.

Input values are parsed strictly:

* the whole string must be a number in the input locale: `12abc` is rejected, not read as 12;
* digit group separators are optional but must be well placed: for en-US, `1,234.56` and `1 234.56` are accepted,
  `12,34` is not;
* exponent notation such as `1E5` is not accepted;
* all digits must be from one digit set: `١٢` or `12`, but not `١2` (as in Java, any one set is accepted in any
  locale);
* the invisible direction marks that right-to-left locales write around numbers (e.g. ar-KW output starts `‏١٫٢٣٤`
  with U+200F) are ignored at either end, so a number copied from the output parses.

> **Note:** when setting locales and parsing decimal strings, here or elsewhere, it is easy to forget the decimal mark
> of the locale, or to use a locale that shows a different number of decimals than expected.

## Modules

### `core_lib`

The core library: reads, parses, validates and represents currency values and calculates their change in coins and
notes, in any input and output locale Java supports. It has six currencies (see
[Supported currencies](#supported-currencies)); any other currency Java supports, via
[java.util.Currency](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Currency.html), can be
added with one configuration file.

The packages under `com.example.cashregister.core` hold the steps of the change workflow, and common implementations
of each, in this order:

* **Input**: any object, e.g. a file path, an input stream, or the REPL's state. It can also be `CalculateChangeArgs`
  objects already made, which go straight to a change calculator.
* **Input translator**: turns the input into what a parser reads, when needed.
  * The base class is `InputTranslatorBase<TInput, TTranslation>`.
  * `InputStreamTranslatorBase` translates into an input stream, the common case;
    `InputStreamTranslatorFilename` and `InputStreamTranslatorPath` open files.
* **Input parser**: parses the input into a list of `CalculateChangeArgs`, and validates each with
  `CalculateChangeArgsValidator`.
  * The base class is `InputParserBase<TInput>`.
  * `JsonInputParser` parses the JSON input format.
* **Change calculator**: calculates a `CalculateChangeResult` for each `CalculateChangeArgs`.
  * The base class is `ChangeCalculatorBase`; its subclasses differ only in how they choose the pieces.
    * `ChangeCalculatorFewest` gives the fewest pieces. For most currencies that means always taking the largest
      piece that fits; for a non-canonical set like TJS it uses precomputed tables instead (see `FewestPieces`).
    * `ChangeCalculatorMost` gives the most pieces, i.e. all in the smallest piece.
    * `ChangeCalculatorRandom` gives a random mix of pieces.
  * Each calculator has a name: `FEWEST`, `MOST`, `RANDOM`, or `TANGO` for `TangoChangeCalculator` in `tango_lib`.
    `ChangeCalculatorRegistry` collects every calculator bean of the application, so a module's calculators join it
    just by being scanned; the REPL and the REST API look calculators up there by name.
* **Results writer**: `CalculateChangeResultsWriter` writes the results in the JSON output format.

The exception bases are in `com.example.cashregister.core.shared.exceptions` (see
[Design highlights](#design-highlights) for the rule). Two details keep the type alone enough to say whose fault a
failure is: where the project wraps a caught exception that may be either kind, it uses one wrapper class for invalid
input and another for any other failure; and when several reasons are reported together, any invalid input among them
makes the whole group invalid input. A calculation does not throw for one bad row: each row's result holds its
exceptions, and the first one says whose fault the row's failure is. The deliberate exceptions to the common base are
`ByteLimitInputStream`'s three, which must be `IOException`s; the parsers wrap them.

An amount is a `CurrencyValue`, e.g. `$4.35 (USD)`: a currency and a `UnitValue`, the count of minor units, a
`BigInteger`. A coin or note is a `PhysicalCurrency`, e.g. `quarter [$0.25 (USD)]` or
`20 euro cent coin [0,20 € (EUR)]`.

The subclasses of `PhysicalConverterBase` turn a `CurrencyValue` into pieces, one for each calculator:
`PhysicalConverterFewest`, `PhysicalConverterMost` and `PhysicalConverterRandom`. `PhysicalConverterBase` also checks
that the pieces add up to exactly the value converted.

`PhysicalConverterFewest` hands the work to a `FewestPieces`, which `PhysicalSetMap` creates once per set when it
loads. There are two kinds, chosen by `PearsonCanonicalCheck` (Pearson's test for canonical sets):

* `GreedyFewest`, for a canonical set: always take the largest piece that fits.
* `TableFewest`, for a non-canonical set: look the answer up in a `RemainderTable`, indexed by the remainder after
  dividing by the largest piece, so that converting any value is a lookup whose cost does not depend on the value; a
  `SmallValueTable` covers the few small values the remainder table cannot answer.

`PieceUnits` counts each piece in units of the set's smallest piece, which the tables work in. The class documentation
of each explains the method, with examples.

`PhysicalSetConfigParser` reads the physical set JSON files into `PhysicalSetConfig` objects, and `PhysicalSetMap`
holds the result, one set per currency; it also checks whether a currency or a value can be paid in its pieces.

### `tango_lib`

"Tango" is this project's name for its original brief: read `owed,tendered` lines from a text file, e.g. `2.12,3.00`,
and write the change in the fewest pieces, except that when the owed amount in minor units is divisible by 3, the
change is a random mix of pieces. A line with any other number of values, such as `1,234.00,2.00`, is rejected, so an
amount contains no comma: no comma digit grouping (a space still groups, e.g. `1 234.00,2000.00`), and no input locale
whose decimal mark is a comma.

* `TangoChangeCalculator` applies that rule; the divisor is a setting, 3 by default (see
  [`tango.properties`](#tangoproperties)). For example, an owed 1.50 USD is 150 cents, which is divisible by 3.
* `TangoInputParser` parses the Tango input format into calculate change args. A blank line, or one that cannot be
  parsed, gives an error result for that line; the other lines are still calculated. Bytes that are not valid UTF-8
  anywhere in the file reject the whole file (see [Requirements](#requirements)).
* `TangoResultsWriter` writes two outputs. The change output and error summary holds one line per input line: the
  change, written by `PhysicalCurrencyFormat` in the output locale, e.g. `[quarter [$0.25 (USD)]:3]`, or an error line
  with the row's id, e.g. ` E: see the error details for id: 0f8e…`. The error details, in the JSON output format,
  explain each error under the same `id`.
* `TangoProperties` holds the Tango settings.

### `desktop_demo_app`

A small Swing application: choose an input file, in the Tango format or the [JSON format](#json-file-formats), and see
the results. Start it as in [Quick start](#quick-start); a file dialog opens on a folder of sample inputs. To skip the
dialog, give the input file as an argument, e.g.
`./gradlew :desktop_demo_app:bootRun --args='--inputFile=/path/to/input.txt'`; a relative path is resolved against the
`desktop_demo_app` directory, which is the working directory of `bootRun`. Cancelling the file dialog exits the
application.

A Tango input file is calculated by the Tango calculator, and the window shows:

* the configuration of the application;
* the input file (`INPUT`);
* the change output and error summary (`CHANGE OUTPUT AND ERROR SUMMARY`);
* the error details (`ERROR DETAILS`).

A file whose name ends in `.json` is read in the [JSON input format](#json-input-files) and calculated by the fewest
pieces calculator; the window then shows the configuration, the input (`INPUT`) and the JSON output (`OUTPUT`).

Each section names its file, so the files can be examined or copied. The files are deleted when the application is
closed, except an input file of the user's own, given with `--inputFile` or picked outside the samples in the file
dialog.

### `repl_demo_app`

A Spring Shell REPL for trying things by hand. Build and start its jar as in [Quick start](#quick-start), and at the
Spring Shell prompt enter `repl`. The REPL then asks, in turn, for the currency, the input locale, the output
locale, the owed and tendered values, and the calculator, prints the result, and starts again.

The REPL needs a terminal for both its input and its output: Spring Shell reads its commands through the JVM's
console, which Java provides only when both are a terminal. Without one, the application prints its banner and ends.
So `./gradlew :repl_demo_app:bootRun` does not start the REPL, since Gradle connects the application to pipes, and
neither does piping into or out of the jar, e.g. `java -jar ... | tee repl.log`.

* The currency, input locale and output locale default to the configured ones, and the calculator to `FEWEST`. A
  blank line keeps the current value; a new value is kept until it is changed again or the application exits.
  Currency codes and calculator names may be typed in any case, e.g. `eur` or `most`.
* The owed and tendered values have no default: a blank line asks again.
* An invalid value, e.g. an unknown currency code, shows the error and its causes, and asks again.

To stop:

1. Enter `/exit` at any prompt, or end the input (Control-D), to return to the Spring Shell prompt. There, `exit` (or
   `quit`) ends the application, and `repl` starts the REPL again, with the previous currency, locales and calculator.
2. Press Control-C to end the application at once.

### `rest_demo_app`

A REST API (Spring MVC) that describes itself with OpenAPI and serves a Swagger UI page, from which requests can be
tried in a browser. It adds no calculation of its own: a request goes through the same parser, change calculators and
results writer as a JSON input file, so the request body is the JSON input format, the response is the JSON output
format, and the same limits apply (`cashregister.max-input-bytes`, `cashregister.max-input-rows` and
`cashregister.max-tendered-units`, see [Configuration](#configuration)).

Start it as in [Quick start](#quick-start); on another port:
`./gradlew :rest_demo_app:bootRun --args='--server.port=9090'`. Once the console shows `Started RestApplication`, the
server runs until it is stopped, e.g. with Control-C. It listens on `127.0.0.1` only (see `application.properties` in
the module): the API has no authentication, so it is not reachable from other machines. It also answers only requests
addressed to `127.0.0.1`, `[::1]` or `localhost`, before reading them, so a web page open in a browser on the same
machine cannot reach it through DNS rebinding either.

The endpoints:

* `POST /api/change`: calculates the change for each owed and tendered pair in the request body. Two optional query
  parameters:
  * `calculator`: `FEWEST` (the default), `MOST`, `RANDOM` or `TANGO`.
  * `outputLocale`: an IETF BCP 47 language tag, e.g. `fr-FR`, which decides how the owed, tendered, change and piece
    values in the response are written (error messages use the configured output locale); without it, the configured
    output locale is used. Any well-formed tag is accepted; one that Java has no locale data for, such as `und` or
    `zz`, writes the amounts the way the root locale does, e.g. `US$ 1.00 (USD)`, with a no-break space (U+00A0) after
    `US$`.
* `GET /swagger-ui.html`: the Swagger UI page. Its "Try it out" button fills in an example request, which "Execute"
  sends to the running application.
* `GET /v3/api-docs` (JSON) and `GET /v3/api-docs.yaml`: the OpenAPI description. Both, and the Swagger UI page, can be
  turned off in `application.properties` (`springdoc.api-docs.enabled` and `springdoc.swagger-ui.enabled`).

For example:

```bash
curl -X POST 'http://127.0.0.1:8080/api/change?calculator=MOST&outputLocale=fr-FR' \
     -H 'Content-Type: application/json' \
     -d '{"currency":"EUR","inputLocale":"fr-FR","owedAndTenderedList":[{"owed":"3,00","tendered":"5,50"}]}'
```

The answers:

| Status | When |
|---|---|
| 200 | The results, one per row. A row that cannot be calculated, e.g. less tendered than owed, carries its exceptions in its result; the other rows are still answered. |
| 400 | The request as a whole is invalid input: an unknown or blank calculator, a blank or malformed output locale, or a problem with the body as a whole (see [JSON input files](#json-input-files)), e.g. JSON that does not parse, no rows, too many rows, or a body over `cashregister.max-input-bytes`. |
| 403 | The `Host` header names anything but `127.0.0.1`, `[::1]` or `localhost`. |
| 405, 406, 415 | A method other than POST or OPTIONS; an `Accept` header that rules out JSON; a body not sent as `application/json`. Spring MVC answers these itself, except TRACE, which the embedded Tomcat server rejects with 405 before the application's filters and controllers run, whatever the `Host`; Spring Boot's default error body then answers it, not problem details. |
| 500 | The application failed. For the project's own exceptions, the `detail` is a fixed text and the cause is written to the log; any other failure gets Spring Boot's default error body. |

The 400, 403 and 500 answers of the project's own errors have an RFC 9457 "problem details" body, whose `detail` says
what was wrong, for example:

```json
{"detail":"unknown change calculator: BOGUS; available: [FEWEST, MOST, RANDOM, TANGO]","status":400,"title":"Bad Request"}
```

A body over `cashregister.max-input-bytes` is answered with 400 as soon as the limit is read; the rest of it is never
parsed. The server then reads and discards up to 2 MiB more (Tomcat's `server.tomcat.max-swallow-size`) and, past that,
closes the connection, so a client still sending a much larger body may see the connection close instead of the 400.

## JSON file formats

The JSON input and output formats are used by the `desktop_demo_app` JSON workflow and by the `rest_demo_app` request
and response bodies.

### JSON input files

The JSON format exists because the Tango text format separates owed and tendered with a comma, which is the decimal
mark in many locales, e.g. France. JSON carries the currency and the input locale with the data; when either is left
out, the configured one is used, as for the Tango format.

Its properties:

* `currency` (optional): the ISO 4217 currency code, e.g. `"EUR"`, in upper case.
* `inputLocale` (optional): the IETF BCP 47 language tag of the input locale, e.g. `"fr-FR"`, checked as the other
  locales are (see [Locales and number parsing](#locales-and-number-parsing)), so e.g. `"fr_FR"` is rejected.
* `owedAndTenderedList`: the owed and tendered entries to calculate change for.

An entry that cannot be parsed, such as `null`, one with a missing value, or `{"owed" : "abc", "tendered" : "2,00"}`,
gives an error result in its place, and the other entries are still calculated, as with a bad line in a Tango file. Only
a problem with the file as a whole stops it: JSON that cannot be read (including bytes that are not valid UTF-8), input
over `cashregister.max-input-bytes`, a `null` document, an unknown property (in the document or in an entry), a
`currency` or `inputLocale` that is given but blank, a `currency` that is not an ISO 4217 code, an `inputLocale` that is
not a well-formed language tag, a value of the wrong JSON type (an entry that is not an object or `null`, e.g. `"abc"`;
an `owed`, `tendered`, `currency` or `inputLocale` that is an object or an array; or an `owedAndTenderedList` that is
not an array), a missing or empty `owedAndTenderedList`, or more entries than `cashregister.max-input-rows`.

Jackson's defaults read a number or `true`/`false` as its text rather than fail, so `"owed" : 2.12` is calculated as
`"2.12"`, and `"owed" : true` fails only its own row.

For example:

```json
{
  "currency" : "EUR",
  "inputLocale" : "fr-FR",
  "owedAndTenderedList" : [ {
    "owed" : "3,00",
    "tendered" : "5,50"
  }, {
    "owed" : "3,50",
    "tendered" : "1,00"
  }, {
    "owed" : "3,50",
    "tendered" : "5,00"
  } ]
}
```

### JSON output files

The JSON output format is the output of the JSON workflow and the REST API; the Tango workflow writes its error details
in it too. Its keys:

* `outputLocale`: the IETF BCP 47 language tag of the output locale the amounts are written in.
* `results`: one entry per input row, each with:
  * `id`: identifies the result, e.g. from a Tango error line.
  * `calculator`: the name of the calculator used, e.g. `FEWEST`.
  * `owed` and `tendered`: the row's amounts, both `null` when either could not be parsed (e.g. `"abc"`).
  * `change`: the change, e.g. `$0.00 (USD)` for exact payment, or `null` when the row failed.
  * `pieces`: the change as coins and notes, largest first, each with its `name`, its `value` and its `count`; empty
    when there is none.
  * `errors`: why the row has no change, each reason once, or empty when it succeeded. Each has a `type` (the
    exception's simple class name, without its package or enclosing class), a `message`, and `invalidInput`: `true`
    when the input was wrong (the user can fix it), `false` when the application failed.

For example, the output of the `fr-FR` input example above, written in the configured output locale, `en-US`, so
`3,00` becomes `€3.00`:

```json
{
  "outputLocale" : "en-US",
  "results" : [ {
    "id" : "06a0cbf5-6910-4517-a319-a71ef6d7196e",
    "calculator" : "FEWEST",
    "owed" : "€3.00 (EUR)",
    "tendered" : "€5.50 (EUR)",
    "change" : "€2.50 (EUR)",
    "pieces" : [ {
      "name" : "two euro coin",
      "value" : "€2.00 (EUR)",
      "count" : 1
    }, {
      "name" : "50 euro cent coin",
      "value" : "€0.50 (EUR)",
      "count" : 1
    } ],
    "errors" : [ ]
  }, {
    "id" : "2c94e26a-cd20-4c37-8bfe-abfd9f444ab2",
    "calculator" : "FEWEST",
    "owed" : "€3.50 (EUR)",
    "tendered" : "€1.00 (EUR)",
    "change" : null,
    "pieces" : [ ],
    "errors" : [ {
      "type" : "TenderedValueLessThanOwedValueException",
      "message" : "the tendered value must not be less than the owed value",
      "invalidInput" : true
    } ]
  }, {
    "id" : "31e93630-6c37-47ba-9df9-9435101b6ea3",
    "calculator" : "FEWEST",
    "owed" : "€3.50 (EUR)",
    "tendered" : "€5.00 (EUR)",
    "change" : "€1.50 (EUR)",
    "pieces" : [ {
      "name" : "one euro coin",
      "value" : "€1.00 (EUR)",
      "count" : 1
    }, {
      "name" : "50 euro cent coin",
      "value" : "€0.50 (EUR)",
      "count" : 1
    } ],
    "errors" : [ ]
  } ]
}
```

## Copyright

Copyright (c) 2019-2026 Jm6CnDDXBwFTakS. All rights reserved. Shared to be read and reviewed; see [LICENSE](LICENSE).
