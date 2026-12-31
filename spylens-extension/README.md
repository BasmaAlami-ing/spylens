# SpyLens : extension Chrome

L'extension ajoute un panneau sur le côté de Chrome. Sur la page d'un produit, elle lit le nom, le prix
et le stock, puis permet de suivre ce produit : SpyLens relit ensuite son prix automatiquement et
prévient par email quand il change.

## Avant de commencer

- Chrome 116 ou plus récent
- Node.js 18 ou plus récent (seulement pour construire l'extension)
- La plateforme SpyLens démarrée : `docker compose up -d` à la racine du projet

## Installer

```powershell
cd spylens-extension
npm install
npm run build
```

Dans Chrome :

1. Ouvrir `chrome://extensions` et activer le **Mode développeur**.
2. Cliquer sur **Charger l'extension non empaquetée**.
3. Choisir le dossier `spylens-extension/dist`.

Sans rien construire : télécharger le fichier zip de l'extension sur la page
[Releases](https://github.com/BasmaAlami-ing/spylens/releases), le décompresser, puis choisir ce dossier
à l'étape 3.

## Suivre un produit

1. Ouvrir la page d'un produit et cliquer sur l'icône SpyLens.
2. Cliquer sur **Connexion**. Le compte est le même que celui du tableau de bord ; il peut aussi être
   créé ici.
3. Cliquer sur **Analyser** : le nom, l'image, le prix et le stock s'affichent.
4. Cliquer sur **Suivre**.

Trois alertes email sont alors créées : baisse de prix, retour en stock et prix anormal. Le prix est relu
toutes les heures, même quand Chrome est fermé, tant que la plateforme est démarrée.

Les emails partent seulement si l'envoi est configuré dans le fichier `.env` (voir le
[README principal](../README.md)).

## Le panneau

| Onglet | Ce qu'il contient |
|---|---|
| **Produit** | l'analyse de la page et, une fois le produit suivi : la courbe de prix, la prévision à 7 jours, la probabilité de baisse, les alertes email et le comparatif entre boutiques |
| **Boutiques** | les boutiques concurrentes suivies : en ajouter ou en retirer |
| **Alertes** | toutes les alertes, avec un interrupteur pour activer ou désactiver chacune |

Dans le comparatif, **✕** écarte un produit rapproché par erreur et **✓ C'est le même** confirme un
produit proposé.

## Comment le prix est trouvé

L'extension lit la page ouverte et essaie, dans cet ordre :

1. les données produit JSON-LD, que beaucoup de boutiques publient pour les moteurs de recherche ;
2. les données des boutiques Shopify ;
3. les balises `meta` de la page, puis un élément dont la classe contient « price ».

Ces sources se complètent : si la première donne le nom sans le prix, le prix vient de la suivante. Si
aucune ne donne de résultat, l'adresse de la page est envoyée à l'API, qui interroge le moteur Python.

## Problèmes fréquents

- **Le prix affiche « — »** : la page décrit le produit, mais pas son prix. Vérifier que c'est bien la
  page d'un seul produit, attendre la fin du chargement, puis cliquer de nouveau sur **Analyser**.
- **« Stock inconnu »** : la boutique n'indique pas le stock dans sa page. Le prix peut quand même être suivi.
- **Le prix d'un produit suivi ne bouge jamais** : certains grands sites, comme Amazon ou la Fnac, bloquent
  la relecture automatique. SpyLens garde alors le prix lu par l'extension au moment du suivi.
- **« Impossible de joindre l'API »** ou **« Impossible de joindre le serveur »** : la plateforme n'est pas
  démarrée. Lancer `docker compose up -d` et attendre environ 30 secondes.
- **Un changement du code n'apparaît pas** : relancer `npm run build`, puis cliquer sur la flèche
  d'actualisation de SpyLens dans `chrome://extensions`.

## Organisation du code

| Fichier | Rôle |
|---|---|
| `manifest.json` | nom, version, icônes et autorisations de l'extension |
| `src/background.ts` | ouvre le panneau au clic sur l'icône |
| `src/content.ts` | lit le produit dans la page ouverte |
| `src/panel/` | le panneau, en React |

L'adresse de l'API (`http://localhost:8080`) est définie par `API_BASE` dans `src/panel/App.tsx`. Si le port
change, la modifier et relancer `npm run build`.

Pendant le développement, `npm run dev` reconstruit l'extension à chaque modification.
