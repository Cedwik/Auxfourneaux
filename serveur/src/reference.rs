//! Données de référence et conversions : températures à cœur, remplacements, fruits et légumes de saison,
//! tasses et onces, moule. Traduction de `Kitchen.java` de l'application.

use serde_json::{json, Value};

const TEMPS: &[&[&str]] = &[
    &["Bœuf, agneau, canard (pièces entières)", "Bleu", "45 à 50 °C", "Saignant", "50 à 54 °C", "À point", "55 à 60 °C",
        "Bien cuit", "65 °C et plus", "Agneau rosé", "58 °C", "Magret de canard rosé", "54 à 57 °C"],
    &["Porc et veau", "Filet mignon, carré de porc juste rosé", "63 °C, puis 3 min de repos", "Rôti de veau", "58 à 62 °C",
        "Porc effiloché (pulled pork)", "90 à 95 °C"],
    &["À cuire à cœur (sécurité)", "Volaille (poulet, dinde)", "74 °C", "Viande hachée (burger, boulettes)", "71 °C",
        "Saucisses crues", "71 °C", "Plats réchauffés et restes", "74 °C"],
    &["Poissons", "Saumon nacré", "45 à 50 °C", "Poisson blanc", "55 à 60 °C", "Poisson cuit à fond", "63 °C"],
    &["Pains", "Pain", "93 à 98 °C", "Brioche, potato buns", "88 °C"],
];

const TEMPS_NOTE: &str = "Mesurer au cœur, dans la partie la plus épaisse, loin de l'os. \
Une viande gagne encore 2 à 5 °C au repos : la sortir un peu avant la température visée.";

/// Astuces de cuisine : titre, puis l'astuce.
const TIPS: &[&str] = &[
    "Blancs en neige : quand s'arrêter",
    "Trois stades : mousseux (continuer), neige souple, puis bec d'oiseau : brillants, la pointe se courbe au bout du fouet. Pour une mousse, s'arrêter au bec d'oiseau.",
    "Blancs en neige : bien les monter",
    "Bol en verre ou inox parfaitement propre, aucune trace de jaune ni de gras, blancs à température ambiante. Une pincée de sel ou quelques gouttes de citron au départ.",
    "Serrer les blancs",
    "Ajouter le sucre en pluie à la fin et fouetter encore 30 s à 1 min : ils deviennent fermes, brillants et ne rendent plus d'eau. Les utiliser tout de suite.",
    "Blancs qui rendent de l'eau",
    "Ils ont attendu ou ont été trop battus. Refouetter 20 à 30 s avec une pincée de sucre. Granuleux : ajouter un blanc frais et refouetter. Ne pas verser le liquide du fond.",
    "Chocolat qui fige avec les jaunes",
    "Ajouter 1 à 2 c. à s. de lait ou de crème très chauds et fouetter vivement (ou mixer). Si besoin, quelques secondes au bain-marie en fouettant.",
    "Éviter que le chocolat fige",
    "Œufs à température ambiante, chocolat tiédi vers 40 à 45 °C, jaunes fouettés d'abord avec le sucre ou ajoutés un par un.",
    "Jaunes et sucre",
    "Ne jamais laisser le sucre posé sur les jaunes sans remuer : il les « cuit » et forme des grains. Fouetter aussitôt.",
    "Incorporer les blancs",
    "Fouetter franchement un quart des blancs dans la préparation pour la détendre, puis ajouter le reste à la maryse en soulevant la masse du fond vers le haut.",
    "Mousse au chocolat trop liquide",
    "La laisser prendre une nuit (crème dense), ou ajouter 2 à 3 blancs bien montés, ou 15 à 20 cl de crème fouettée. Sinon, la cuire 20 à 25 min à 180 °C comme un fondant.",
    "Buns bien plats",
    "Les faire lever et cuire dans des cercles de 10 cm (ou des anneaux de papier alu plié). Les couvrir d'un torchon à la sortie du four pour qu'ils restent moelleux.",
];

const SUBS: &[&str] = &[
    "Babeurre (lait battu), 250 ml", "250 ml de lait + 1 c. à s. de jus de citron ou de vinaigre, 10 min de repos",
    "Levure fraîche, 21 g", "7 g de levure sèche (3 fois moins)",
    "Levure sèche, 7 g", "21 g de levure fraîche (3 fois plus)",
    "Levure chimique, 1 c. à c.", "¼ c. à c. de bicarbonate + ½ c. à c. de vinaigre ou de jus de citron",
    "Beurre (gâteau), 100 g", "80 g d'huile neutre",
    "Crème fraîche", "Yaourt grec ou mascarpone (le yaourt ne doit pas bouillir)",
    "Crème liquide (sauce), 20 cl", "15 cl de lait + 50 g de beurre fondu",
    "Œuf (gâteau), 1", "60 g de compote de pommes, ou ½ banane écrasée",
    "Sucre, 100 g", "75 g de miel (20 ml de liquide en moins, four 10 °C plus bas)",
    "Sucre vanillé, 1 sachet", "7 g de sucre + ½ c. à c. d'extrait de vanille",
    "Farine pour épaissir, 1 c. à s.", "½ c. à s. de maïzena délayée dans un peu d'eau froide",
    "Vin blanc (sauce)", "Même quantité de bouillon + 1 c. à s. de vinaigre de cidre",
    "Chapelure", "Biscottes ou corn flakes écrasés",
    "Ail frais, 1 gousse", "¼ c. à c. d'ail en poudre",
    "Herbes fraîches, 1 c. à s.", "1 c. à c. d'herbes séchées",
    "Mascarpone", "Ricotta + un peu de crème",
    "Parmesan", "Grana padano ou pecorino",
];

const MONTHS: &[&str] = &["Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"];

const VEG: &[&str] = &[
    "Chicon, chou de Bruxelles, chou rouge, chou blanc, chou de Savoie, poireau, céleri-rave, panais, carotte, betterave rouge, salsifis, topinambour, mâche, oignon",
    "Chicon, chou de Bruxelles, chou rouge, chou blanc, poireau, céleri-rave, panais, carotte, betterave rouge, salsifis, topinambour, mâche",
    "Chicon, poireau, chou blanc, panais, carotte, céleri-rave, épinard, mâche, radis",
    "Asperge (fin avril), épinard, radis, laitue, chicon, poireau, oignon nouveau",
    "Asperge, épinard, radis, laitue, chou-rave, oignon nouveau, petits pois (fin mai)",
    "Asperge (jusqu'à la Saint-Jean), petits pois, fèves, courgette, laitue, radis, concombre, chou-fleur, carotte nouvelle",
    "Courgette, tomate, concombre, haricot vert, fèves, petits pois, chou-fleur, brocoli, laitue, betterave, carotte",
    "Tomate, courgette, haricot vert, poivron, concombre, maïs, brocoli, chou-fleur, laitue, aubergine",
    "Tomate, courgette, haricot vert, poireau, potiron, brocoli, chou-fleur, céleri, carotte, maïs, épinard",
    "Potiron, potimarron, poireau, chou de Bruxelles, céleri-rave, carotte, panais, chicon, épinard, champignons, betterave",
    "Chou de Bruxelles, chicon, poireau, potiron, céleri-rave, panais, salsifis, topinambour, chou rouge, carotte, betterave, mâche",
    "Chou de Bruxelles, chicon, poireau, chou rouge, céleri-rave, panais, salsifis, topinambour, carotte, mâche",
];

const FRUITS: &[&str] = &[
    "Pomme, poire (de conservation)", "Pomme, poire (de conservation)", "Pomme, poire (de conservation)",
    "Rhubarbe, pomme (de conservation)", "Rhubarbe, fraise (début)", "Fraise, cerise, rhubarbe, groseille (fin juin)",
    "Fraise, cerise, framboise, groseille, cassis, myrtille", "Framboise, mûre, myrtille, prune, mirabelle, premières pommes et poires",
    "Pomme, poire, prune, quetsche, mûre, raisin, framboise", "Pomme, poire, raisin, coing, noix, châtaigne",
    "Pomme, poire, coing, noix, châtaigne", "Pomme, poire, noix",
];

pub const CUP_KINDS: &[&str] = &["Liquide", "Farine", "Sucre", "Cassonade", "Sucre glace", "Beurre", "Riz", "Flocons d'avoine", "Cacao"];
const CUP_GRAMS: &[f64] = &[240.0, 125.0, 200.0, 220.0, 120.0, 227.0, 185.0, 90.0, 85.0];
pub const UNITS: &[&str] = &["tasse (cup)", "c. à s.", "c. à c.", "once (oz)", "livre (lb)", "fl oz", "°F", "°C", "thermostat", "pouce (inch)"];

/// Tout ce qu'affichent les pages de référence du site.
pub fn all() -> Value {
    let temps: Vec<Value> = TEMPS
        .iter()
        .map(|s| json!({"title": s[0], "rows": s[1..].chunks(2).map(|p| json!([p[0], p[1]])).collect::<Vec<_>>()}))
        .collect();
    let subs: Vec<Value> = SUBS.chunks(2).map(|p| json!([p[0], p[1]])).collect();
    let season: Vec<Value> = (0..12).map(|i| json!({"month": MONTHS[i], "veg": VEG[i], "fruits": FRUITS[i]})).collect();
    let tips: Vec<Value> = TIPS.chunks(2).map(|p| json!([p[0], p[1]])).collect();
    json!({"temps": temps, "tempsNote": TEMPS_NOTE, "subs": subs, "tips": tips, "season": season, "cupKinds": CUP_KINDS, "units": UNITS})
}

/// Arrondi lisible : 5 près au-dessus de 100, 1 près au-dessus de 10, sinon 0,5 près ; virgule française.
pub fn fmt(v: f64) -> String {
    let r = if v.abs() >= 100.0 {
        (v / 5.0).round() * 5.0
    } else if v.abs() >= 10.0 {
        v.round()
    } else {
        (v * 2.0).round() / 2.0
    };
    if r == r.floor() {
        format!("{}", r as i64)
    } else {
        format!("{r}").replace('.', ",")
    }
}

fn thermo(celsius: f64) -> String {
    let t = celsius / 30.0;
    if !(1.0..=10.0).contains(&t) {
        return String::new();
    }
    format!(" (thermostat {})", fmt((t * 2.0).round() / 2.0))
}

/// Conversion de « value » dans l'unité u (index de UNITS) ; kind = index de CUP_KINDS pour les tasses.
pub fn convert(value: f64, u: usize, kind: usize) -> String {
    let kind = kind.min(CUP_KINDS.len() - 1);
    match u {
        0 => {
            if kind == 0 {
                format!("{} ml", fmt(value * 240.0))
            } else {
                format!("{} g de {}", fmt(value * CUP_GRAMS[kind]), CUP_KINDS[kind].to_lowercase())
            }
        }
        1 => format!("{} ml", fmt(value * 15.0)),
        2 => format!("{} ml", fmt(value * 5.0)),
        3 => format!("{} g", fmt(value * 28.35)),
        4 => format!("{} g", fmt(value * 453.6)),
        5 => format!("{} ml", fmt(value * 29.57)),
        6 => {
            let c = (value - 32.0) * 5.0 / 9.0;
            format!("{} °C{}", fmt(c), thermo(c))
        }
        7 => format!("{} °F{}", fmt(value * 9.0 / 5.0 + 32.0), thermo(value)),
        8 => format!("{} °C", fmt(value * 30.0)),
        _ => format!("{} cm", fmt(value * 2.54)),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn conversions() {
        assert_eq!(convert(1.0, 0, 0), "240 ml");
        assert_eq!(convert(1.0, 0, 1), "125 g de farine");
        assert_eq!(convert(350.0, 6, 0), "175 °C (thermostat 6)");
        assert_eq!(convert(180.0, 7, 0), "355 °F (thermostat 6)");
        assert_eq!(convert(2.0, 3, 0), "57 g");
        assert_eq!(convert(6.0, 8, 0), "180 °C");
        assert_eq!(fmt(2.25), "2,5");
        let a = all();
        assert_eq!(a["season"].as_array().unwrap().len(), 12);
        assert_eq!(a["subs"].as_array().unwrap().len(), 17);
    }
}
