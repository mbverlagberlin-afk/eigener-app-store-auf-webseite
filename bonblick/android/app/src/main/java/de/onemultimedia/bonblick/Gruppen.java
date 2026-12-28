package de.onemultimedia.bonblick;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Ordnet Waren für die Auswertung einem Bereich zu. Was nicht stimmt, ändert der Nutzer einmal und Bonblick merkt es sich. */
final class Gruppen {
    static final String PFAND = "Pfand", SONST = "Sonstiges", DROGERIE = "Haushalt und Drogerie", TANKEN = "Tanken";
    /** Die Reihenfolge zählt: „Apfelsaft“ ist ein Getränk, „Milchschokolade“ etwas Süßes. */
    private static final Map<String, Pattern> WORTE = new LinkedHashMap<>();
    private static void neu(String name, String worte) { WORTE.put(name, Pattern.compile(worte)); }
    static {
        neu("Tierbedarf", "katze|hund(?!ert)|whiskas|felix|pedigree|sheba|tiernahr|tierfutter|vogelfutter|\\bstreu\\b|katzenstreu|kitekat|frolic");
        neu(TANKEN, "\\bsuper\\s?(?:e5|e10|plus|95)|\\bdiesel|benzin|kraftstoff|adblue|autogas|\\be10\\b");
        neu(DROGERIE, "shampoo|spuel|waschm|wasch|toilet|kuechenr|\\bkuechentuech|taschentuech|\\btemp[oe]\\b|zahn|seife|duschg|dusch|deo\\b|deospray|\\bcreme?dusch|bodylotion|nivea|reinig|putz|muellb|muellbeut|beutel|alufol|frischhalte|backpapier|windel|pampers|damenbind|tampon|slipeinl|rasier|kerze|batterie|servietten|schwamm|entkalk|weichsp|persil|ariel|lenor|\\bpril\\b|\\bfrosch\\b|domestos|calgon|wattest|wattepad|pflaster|sonnenmilch|sonnencreme|haarsp|haarfarb|tragetasch|tuete|klopapier|gluehb|leuchtm");
        neu("Getränke", "saft|wasser|\\bcola|coca|pepsi|fanta|sprite|limo(?!n)|limonade|schorle|\\bbier|pils|weizen(?:bier|\\b)|radler|(?<!sch)wein(?!ess|trau|brand)|\\bsekt|prosecco|riesling|merlot|chardonnay|burgunder|kaffee|cafe|espresso|cappucc|\\btee\\b|tee$|eistee|energy|red ?bull|monster|smoothie|nektar|vodka|wodka|whisk|\\brum\\b|\\bgin\\b|tequila|cappuc|latte\\b|likoer|schnaps|weinbrand|kroenung|spezi\\b|mezzo|volvic|gerolst|\\bhaferdr|haferdrink|mandeldr|sojadr|kakao|sprudel|mineralw|aperol|kombucha|ice ?tea");
        neu("Süßes und Snacks", "schoko|keks|kuchen|torte|chips|bonbon|gummi|haribo|riegel|duplo|bueno|kinder |milka|ritter|snickers|mars\\b|twix|bounty|hanuta|\\beis\\b|eiscreme|magnum|praline|nougat|waffel|muffin|donut|flips|erdnu|nuesse|nuss\\b|nussmix|cashew|mandeln|pistaz|salzst|cracker|popcorn|kaugummi|lakritz|marzipan|lebkuchen|spekulat|stollen|pudding|nutella|marmelad|konfituer|honig|cookie|oreo|gebaeck|croissant|berliner\\b|rosinen|studentenf|toffifee|merci|raffaello|knoppers|zucker(?!mais|schot|erb)");
        neu("Vorräte und Fertiges", "nudel|spaghet|penne|fusilli|spiral|pasta|\\breis\\b|reis$|basmati|mehl|\\boel\\b|oel$|olivenoe|rapsoe|sonnenblumenoe|essig|\\bsalz\\b|pfeffer|gewuerz|ketchup|\\bsenf|mayo|remoul|sauce|sosse|pesto|bruehe|suppe|eintopf|konserve|passiert|tomatenmark|dose|bohnen|linsen|kichererb|hummus|muesli|cornfl|cereal|porridge|flakes|haferfl|flocken|pizza|lasagne|ravioli|tortellini|maultasch|pommes|kroketten|knoedel|puree|\\btofu|falafel|sushi|topf\\b|fertigger|couscous|quinoa|backpulv|hefe\\b|vanill|paniermehl|salat(?!gurke|herz|kopf|mix).*(?:dressing)|dressing|oliven|gewuerzgurk|sauerkraut|mais\\b|wrap|tortilla");
        neu("Fleisch, Wurst und Fisch", "fleisch|wurst|wuerst|schink|salami|haehn|hahn|huehn|pute|rind|schwein|schnitzel|hack|speck|bacon|steak|filet|gyros|kassler|kasseler|gulasch|braten|bratw|wiener|leberk|mett\\b|lyoner|pancetta|frikadel|bulette|nugget|lachs|\\bfisch|fischst|thunf|hering|forelle|garnel|shrimp|matjes|kabeljau|seelachs|mortad|aufschnitt|sucuk|cordon|schlefi");
        neu("Milch, Käse und Eier", "milch|kaes|\\bkase|kase\\b|joghurt|jogh|yoghurt|quark|butter|sahne|schmand|creme f|cremef|mozz|gouda|edamer|emment|camemb|brie\\b|feta|parmes|skyr|kefir|\\bei(?:er)?\\b|eier|margarin|rama\\b|frischk|hirtenk|quargel|ayran|leerdam|philadel|mascarp|ricotta|tilsit|cheddar|halloumi|actimel");
        neu("Brot und Backwaren", "brot|broet|toast|baguette|ciabatta|brezel|laugen|semmel|weck\\b|bagel|knaeck|zwieback|kornspitz|schrippe|backware|fladen|buns?\\b|toasties|pumpern");
        neu("Obst und Gemüse", "apfel|aepfel|birne|banan|orange|mandarin|clement|zitron|limette|trauben|beere|kirsch|pfirsich|nektarin|pflaum|zwetsch|aprikos|melone|kiwi|mango|ananas|avocado|feige|granat|kaki\\b|tomat|gurke|paprika|salat|rucola|feldsal|moehre|karott|kartoff|zwiebel|knobl|lauch|porree|sellerie|kohl|brokk|brocc|blumenk|spinat|zucch|aubergine|champign|pilz|kuerbis|radies|rettich|spargel|erbse|zuckermais|ingwer|petersil|basilik|schnittl|kraeuter|obst|gemuese|rote bete|fenchel|chicor|mangold|pastinak");
    }

    private Gruppen() {}

    static String[] alle() {
        java.util.List<String> l = new java.util.ArrayList<>(WORTE.keySet());
        java.util.Collections.sort(l);
        l.add(PFAND);
        l.add(SONST);
        return l.toArray(new String[0]);
    }

    static String von(String ware, String laden) {
        String s = flach(ware);
        for (Map.Entry<String, Pattern> e : WORTE.entrySet()) if (e.getValue().matcher(s).find()) return e.getKey();
        String l = flach(laden);
        if (Pattern.compile("^dm\\b|rossmann|budni|mueller").matcher(l).find()) return DROGERIE;
        if (Pattern.compile("\\b(?:aral|shell|esso|total|jet|bft|star|agip|eni|hem|avia|tank)").matcher(l).find()) return TANKEN;
        return SONST;
    }

    static String flach(String s) { return s.toLowerCase(Locale.GERMANY).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss").trim(); }
}
