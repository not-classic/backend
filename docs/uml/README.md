# NOT CLASSIC — Diagrammes UML

Sources Mermaid du dossier d'analyse et de conception. Elles s'affichent directement sur GitHub/GitLab,
dans VS Code (extension « Markdown Preview Mermaid Support ») ou sur https://mermaid.live.

| Fichier | Diagramme |
| --- | --- |
| 01-cas-utilisation.mmd | Cas d'utilisation (acteurs, paquetages Boutique, Studio, Commande, Back-office) |
| 02-classes-catalogue.mmd | Classes : catalogue |
| 03-classes-custom-studio.mmd | Classes : Custom Studio |
| 04-classes-commande.mmd | Classes : commande, paiement, livraison, communauté |
| 05-sequence-custom-studio.mmd | Séquence : composer et ajouter au panier |
| 06-sequence-checkout-paiement.mmd | Séquence : checkout et paiement |
| 07-sequence-webhook-paiement.mmd | Séquence : webhook, notifications, fournisseur |
| 08-etats-commande.mmd | États : commande |
| 09-etats-paiement.mmd | États : paiement |
| 10-activite-parcours-achat.mmd | Activité : parcours d'achat |
| 11-composants.mmd | Composants |
| 12-deploiement.mmd | Déploiement |
| 13-modele-physique-postgresql.mmd | Modèle physique PostgreSQL |
| contraintes-postgresql.sql | Contraintes et index clés |

Export en image (Node.js requis) :

```bash
npx -p @mermaid-js/mermaid-cli mmdc -i 02-classes-catalogue.mmd -o 02-classes-catalogue.svg
```
