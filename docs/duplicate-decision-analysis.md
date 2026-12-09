# Phase 6.4 — False Positive Investigation & Decision Refinement

Phase: 6.4 (investigation only)  
Status: INVESTIGATION COMPLETE — NO PRODUCTION BEHAVIOR CHANGED  
Production decision logic modified: NO  
duplicate_pairs persisted: NO  
Phase 6.5 started: NO

## 1. Current production configuration

The authoritative configuration remains unchanged:

| Setting | Value |
| --- | --- |
| Embedding model | `nomic-embed-text` (768 dimensions) |
| Embedding weight | `0.60` |
| Name weight | `0.15` |
| Email weight | `0.10` |
| Phone weight | `0.10` |
| Address weight | `0.05` |
| HIGH confidence band | `>= 0.85` |
| MEDIUM confidence band | `>= 0.70` |
| Explicit Phase 6.4 persistence decision threshold | `>= 0.70` |
| Persistence topK / minSimilarity | `50 / 0.50` |

The Phase 6.2 alternative threshold `0.60`, weight configuration B, and any
change to HIGH/MEDIUM were not adopted.

## 2. Method and evidence

The existing read-only candidate endpoint was called for all 950 active
customers with `topK=50` and `minSimilarity=0.50`. This produced 47,500 raw
candidate rows, canonicalized with the same preference rule as the Phase 6.4
workflow into **32,817 unordered pairs**. All 150 labelled positives were
present in the candidate universe.

Confusion-matrix definitions over that candidate universe:

- **TP**: labelled `(duplicate, original_id)` pair predicted as duplicate.
- **FP**: unlabelled pair predicted as duplicate.
- **FN**: labelled pair not predicted as duplicate.
- **TN**: unlabelled pair not predicted as duplicate.

`original_id` was used only to assign these evaluation labels. It was not used
by any decision rule.

Evidence artifacts:

- `docs/duplicate-decision-analysis-evidence/duplicate-decision-candidates.json`
- `docs/duplicate-decision-analysis-evidence/duplicate-decision-analysis.json`
- `docs/duplicate-decision-analysis-evidence/duplicate-decision-false-positives.csv`
- `docs/duplicate-decision-analysis-evidence/false-positives-table.md`

## 3. 59-FP investigation

At the current rule `hybridScore >= 0.70`:

| Metric | Value |
| --- | ---: |
| TP | 136 |
| FP | 59 |
| FN | 14 |
| TN | 32,608 |
| Precision | 0.6974 |
| Recall | 0.9067 |
| F1 | 0.7884 |

FP composition:

| Pattern | Count |
| --- | ---: |
| non-seed / non-seed | 56 |
| non-seed / seed | 2 |
| seed / seed | 1 |
| Exact normalized name match (`nameSimilarity = 1.0`) | 51 |
| Fuzzy name (`nameSimilarity < 1.0`) | 8 |
| `emailSimilarity = 0` | 59 |
| `phoneSimilarity = 0` | 59 |
| `addressSimilarity < 0.50` | 55 |
| Same name + zero email/phone + address < 0.50 | 48 |
| Same name + zero email/phone + address >= 0.50 | 3 |
| Fuzzy name + zero email/phone + address >= 0.50 | 1 |
| Other | 0 |

FP score ranges:

| Signal | Min | Max |
| --- | ---: | ---: |
| hybridScore | 0.700586 | 0.757296 |
| embeddingSimilarity | 0.901181 | 0.982316 |
| nameSimilarity | 0.750000 | 1.000000 |
| addressSimilarity | 0.117647 | 0.687500 |

The dominant pattern is **same name, different email, different phone, weak or
moderate address**. It is not correct to conclude that a repeated name means
the customers are duplicates: the labelled ground truth explicitly treats
these as distinct customers.

### Complete false-positive detail

All required fields for each of the 59 false positives:

| sourceId | matchedId | hybridScore | confidence | embeddingSimilarity | nameSimilarity | emailSimilarity | phoneSimilarity | addressSimilarity | sourceName | matchedName | sourceEmail | matchedEmail | sourcePhone | matchedPhone | sourceAddress | matchedAddress |
| ---: | ---: | ---: | --- | ---: | ---: | ---: | ---: | ---: | --- | --- | --- | --- | --- | --- | --- | --- |
| 5 | 311 | 0.727699 | MEDIUM | 0.943600 | 1.000000 | 0.000000 | 0.000000 | 0.230769 | Hind Alaoui | Hind Alaoui | hind.alaoui@menara.ma | hind.alaoui2@menara.ma | +212 7 73 24 90 08 | 01 40 47 38 17 | 59, rue Rocher | 60, boulevard Margot Boulay |
| 5 | 935 | 0.703326 | MEDIUM | 0.925500 | 0.916667 | 0.000000 | 0.000000 | 0.210526 | Hind Alaoui | Hind Alaopui | hind.alaoui@menara.ma | hind.alaoui2@menara.net | +212 7 73 24 90 08 | +33140473817 | 59, rue Rocher | 60, Bd Margot Boulay |
| 6 | 537 | 0.730734 | MEDIUM | 0.915807 | 1.000000 | 0.000000 | 0.000000 | 0.625000 | Anas Lahlou | Anas Lahlou | anas.lahlou@mail.ma | anas.lahlou2@outlook.fr | 07 81 46 20 47 | 07 97 80 07 07 | 34, chemin Henry | 4, chemin Bernier |
| 21 | 567 | 0.711764 | MEDIUM | 0.918730 | 1.000000 | 0.000000 | 0.000000 | 0.210526 | Amine Lahlou | Amine Lahlou | amine.lahlou@outlook.fr | amine.lahlou@hotmail.fr | 03 09 65 30 35 | 03 01 43 88 14 | 38, rue de Toussaint | 4, chemin Langlois |
| 40 | 515 | 0.717383 | MEDIUM | 0.930486 | 1.000000 | 0.000000 | 0.000000 | 0.181818 | Sara Kabbaj | Sara Kabbaj | sara.kabbaj@gmail.com | sara.kabbaj@yahoo.fr | 02 34 20 89 13 | 07 09 10 20 43 | 105, boulevard Martel | 20, rue Laurent Lejeune |
| 56 | 306 | 0.721239 | MEDIUM | 0.931232 | 1.000000 | 0.000000 | 0.000000 | 0.250000 | Fatima Ezzahraoui | Fatima Ezzahraoui | fatima.ezzahraoui@mail.ma | fatima.ezzahraoui@gmail.com | 01 17 19 29 49 | 06 72 62 43 87 | 6, avenue de Legendre | boulevard Grondin |
| 56 | 601 | 0.733988 | MEDIUM | 0.948313 | 1.000000 | 0.000000 | 0.000000 | 0.300000 | Fatima Ezzahraoui | Fatima Ezzahraoui | fatima.ezzahraoui@mail.ma | fatima.ezzahraoui@hotmail.fr | 01 17 19 29 49 | +212 6 89 26 78 07 | 6, avenue de Legendre | 27, rue Bernard |
| 68 | 273 | 0.702362 | MEDIUM | 0.932509 | 0.857143 | 0.000000 | 0.000000 | 0.285714 | Sara El Amrani | Aya El Amrani | sara.elamrani@hotmail.fr | aya.elamrani@menara.ma | 01 55 46 81 58 | 07 42 56 42 55 | 52, boulevard Victoire Martin | 79, rue de Mahe |
| 69 | 127 | 0.701172 | MEDIUM | 0.902747 | 1.000000 | 0.000000 | 0.000000 | 0.190476 | Fatima Haddadi | Fatima Haddadi | fatima.haddadi@outlook.fr | fatima.haddadi@laposte.net | 04 55 93 75 34 | 07 48 76 67 37 | 73, boulevard de Bègue | 59, rue Rolland |
| 69 | 408 | 0.729685 | MEDIUM | 0.916142 | 1.000000 | 0.000000 | 0.000000 | 0.600000 | Fatima Haddadi | Fatima Haddadi | fatima.haddadi@outlook.fr | fatima.haddadi@menara.ma | 04 55 93 75 34 | +212 7 13 65 92 79 | 73, boulevard de Bègue | 82, boulevard de Lemonnier |
| 73 | 535 | 0.746008 | MEDIUM | 0.949696 | 1.000000 | 0.000000 | 0.000000 | 0.523810 | Rachid Zerouali | Rachid Zerouali | rachid.zerouali@yahoo.fr | rachid.zerouali2@yahoo.fr | 06 11 37 28 51 | 06 85 27 14 30 | avenue Louise Bruneau | avenue de Royer |
| 75 | 704 | 0.735478 | MEDIUM | 0.959130 | 1.000000 | 0.000000 | 0.000000 | 0.200000 | Imane Lahlou | Imane Lahlou | imane.lahlou@outlook.fr | imane.lahlou2@outlook.fr | 03 15 95 68 97 | 07 98 06 18 45 | 2, rue Joseph Grenier | 7, chemin de Sanchez |
| 76 | 261 | 0.715264 | MEDIUM | 0.911803 | 1.000000 | 0.000000 | 0.000000 | 0.363636 | Rachid Mansouri | Rachid Mansouri | rachid.mansouri@yahoo.fr | rachid.mansouri@gmail.com | 07 12 24 37 29 | +33935697284 | 90, rue Pineau | 27, chemin de Martineau |
| 76 | 891 | 0.701761 | MEDIUM | 0.901181 | 0.933333 | 0.000000 | 0.000000 | 0.421053 | Rachid Mansouri | Rachid Mnsouri | rachid.mansouri@yahoo.fr | rachid-mansouri@gmail.com | 07 12 24 37 29 | 0935697284 | 90, rue Pineau | 27, chemin Martineau |
| 82 | 162 | 0.718915 | MEDIUM | 0.927359 | 1.000000 | 0.000000 | 0.000000 | 0.250000 | Anas El Idrissi | Anas El Idrissi | anas.elidrissi@hotmail.fr | anas.elidrissi@gmail.com | 06 20 00 52 57 | 06 55 11 28 57 | 23, avenue Vincent Allard | 81, rue Faivre |
| 87 | 315 | 0.702822 | MEDIUM | 0.901369 | 1.000000 | 0.000000 | 0.000000 | 0.240000 | Anas Lahlou | Anas Lahlou | anas.lahlou@laposte.net | anas.lahlou@outlook.fr | 05 75 02 97 86 | 07 99 88 03 84 | boulevard Geneviève Dupré | rue de Turpin |
| 88 | 182 | 0.738040 | MEDIUM | 0.961951 | 1.000000 | 0.000000 | 0.000000 | 0.217391 | Ilyas Ouahbi | Ilyas Ouahbi | ilyas.ouahbi@gmail.com | ilyas.ouahbi@laposte.net | 07 23 74 55 81 | 06 33 99 33 90 | avenue Dufour | 321, boulevard Luce Mary |
| 101 | 307 | 0.714660 | MEDIUM | 0.929196 | 1.000000 | 0.000000 | 0.000000 | 0.142857 | Khalid El Amrani | Khalid El Amrani | khalid.elamrani@hotmail.fr | khalid.elamrani@mail.ma | 06 09 60 33 43 | 02 56 58 00 54 | 45, chemin Lebreton | 3, rue Auguste Chauvin |
| 101 | 375 | 0.739144 | MEDIUM | 0.963388 | 1.000000 | 0.000000 | 0.000000 | 0.222222 | Khalid El Amrani | Khalid El Amrani | khalid.elamrani@hotmail.fr | khalid.elamrani@laposte.net | 06 09 60 33 43 | 07 14 53 19 18 | 45, chemin Lebreton | 55, rue Fernandez |
| 119 | 477 | 0.701261 | MEDIUM | 0.933420 | 0.846154 | 0.000000 | 0.000000 | 0.285714 | Sanae Bouazza | Anas Bouazza | sanae.bouazza@mail.ma | anas.bouazza@menara.ma | 06 46 12 87 47 | 07 61 21 28 52 | 3, rue Courtois | rue de Hamon |
| 123 | 366 | 0.707992 | MEDIUM | 0.935195 | 0.750000 | 0.000000 | 0.000000 | 0.687500 | Hamza Chakir | Nadia Chakir | hamza.chakir@outlook.fr | nadia.chakir@outlook.fr | 06 75 41 02 22 | 07 11 37 84 80 | 9, rue Da Costa | 3, rue Marc Coste |
| 143 | 443 | 0.732855 | MEDIUM | 0.944910 | 1.000000 | 0.000000 | 0.000000 | 0.318182 | Khalid Benjelloun | Khalid Benjelloun | khalid.benjelloun@hotmail.fr | khalid.benjelloun@mail.ma | 06 31 55 75 51 | 07 76 06 99 80 | 16, avenue Maryse Weber | avenue Diaz |
| 143 | 717 | 0.716052 | MEDIUM | 0.923420 | 1.000000 | 0.000000 | 0.000000 | 0.240000 | Khalid Benjelloun | Khalid Benjelloun | khalid.benjelloun@hotmail.fr | khalid.benjelloun@gmail.com | 06 31 55 75 51 | 02 25 23 48 37 | 16, avenue Maryse Weber | 32, rue Joseph De Oliveira |
| 203 | 475 | 0.717806 | MEDIUM | 0.921834 | 1.000000 | 0.000000 | 0.000000 | 0.294118 | Mehdi Chakir | Mehdi Chakir | mehdi.chakir@outlook.fr | mehdi.chakir@yahoo.fr | 07 66 58 19 77 | +212 6 80 65 05 73 | 71, rue de Nguyen | 21, chemin Fischer |
| 203 | 790 | 0.713860 | MEDIUM | 0.917544 | 1.000000 | 0.000000 | 0.000000 | 0.266667 | Mehdi Chakir | Mehdi Chakir | mehdi.chakir@outlook.fr | mehdi.chakir2@yahoo.fr | 07 66 58 19 77 | 03 95 46 55 36 | 71, rue de Nguyen | 24, boulevard Bernadette Becker |
| 222 | 366 | 0.711869 | MEDIUM | 0.921743 | 1.000000 | 0.000000 | 0.000000 | 0.176471 | Nadia Chakir | Nadia Chakir | nadia.chakir@yahoo.fr | nadia.chakir@outlook.fr | 06 14 42 20 93 | 07 11 37 84 80 | 5, avenue de Weiss | 3, rue Marc Coste |
| 222 | 510 | 0.715528 | MEDIUM | 0.919398 | 1.000000 | 0.000000 | 0.000000 | 0.277778 | Nadia Chakir | Nadia Chakir | nadia.chakir@yahoo.fr | nadia.chakir@gmail.com | 06 14 42 20 93 | 07 62 38 32 71 | 5, avenue de Weiss | 8, rue de Goncalves |
| 222 | 661 | 0.724434 | MEDIUM | 0.922667 | 1.000000 | 0.000000 | 0.000000 | 0.416667 | Nadia Chakir | Nadia Chakir | nadia.chakir@yahoo.fr | nadia.chakir@hotmail.fr | 06 14 42 20 93 | 06 85 49 34 19 | 5, avenue de Weiss | 68, avenue Cécile Lambert |
| 255 | 684 | 0.727882 | MEDIUM | 0.940701 | 1.000000 | 0.000000 | 0.000000 | 0.269231 | Adam Alaoui | Adam Alaoui | adam.alaoui@mail.ma | adam.alaoui@hotmail.fr | 06 64 58 47 07 | 06 55 18 27 78 | 4, chemin de Étienne | 94, boulevard Aimée Raymond |
| 260 | 541 | 0.728622 | MEDIUM | 0.927912 | 1.000000 | 0.000000 | 0.000000 | 0.437500 | Karim Alaoui | Karim Alaoui | karim.alaoui@outlook.fr | karim.alaoui@mail.ma | 09 42 72 12 67 | +212733694658 | 447, rue Legrand | 40, avenue Girard |
| 269 | 730 | 0.719504 | MEDIUM | 0.936015 | 1.000000 | 0.000000 | 0.000000 | 0.157895 | Omar Alaoui | Omar Alaoui | omar.alaoui@laposte.net | omar.alaoui@gmail.com | 07 13 03 11 45 | 06 09 02 99 61 | 58, chemin Pierre | 721, rue Paul Gallet |
| 287 | 293 | 0.757296 | MEDIUM | 0.972945 | 1.000000 | 0.000000 | 0.000000 | 0.470588 | Ilyas Belhaj | Ilyas Belhaj | ilyas.belhaj@mail.ma | ilyas.belhaj@gmail.com | 07 59 29 51 80 | +212623405779 | 18, rue Dos Santos | 13, rue de Aubert |
| 289 | 328 | 0.722502 | MEDIUM | 0.929170 | 1.000000 | 0.000000 | 0.000000 | 0.300000 | Ayoub Daoudi | Ayoub Daoudi | ayoub.daoudi@yahoo.fr | ayoub.daoudi@gmail.com | 05 23 46 41 25 | 06 22 28 66 05 | 56, chemin de Guillou | 31, avenue de Evrard |
| 306 | 601 | 0.701246 | MEDIUM | 0.908939 | 1.000000 | 0.000000 | 0.000000 | 0.117647 | Fatima Ezzahraoui | Fatima Ezzahraoui | fatima.ezzahraoui@gmail.com | fatima.ezzahraoui@hotmail.fr | 06 72 62 43 87 | +212 6 89 26 78 07 | boulevard Grondin | 27, rue Bernard |
| 307 | 375 | 0.717406 | MEDIUM | 0.921867 | 1.000000 | 0.000000 | 0.000000 | 0.285714 | Khalid El Amrani | Khalid El Amrani | khalid.elamrani@mail.ma | khalid.elamrani@laposte.net | 02 56 58 00 54 | 07 14 53 19 18 | 3, rue Auguste Chauvin | 55, rue Fernandez |
| 315 | 537 | 0.729326 | MEDIUM | 0.944711 | 1.000000 | 0.000000 | 0.000000 | 0.250000 | Anas Lahlou | Anas Lahlou | anas.lahlou@outlook.fr | anas.lahlou2@outlook.fr | 07 99 88 03 84 | 07 97 80 07 07 | rue de Turpin | 4, chemin Bernier |
| 316 | 430 | 0.742723 | MEDIUM | 0.982316 | 0.933333 | 0.000000 | 0.000000 | 0.266667 | Thibault Leroux | Thibaut Leroux | thibault.leroux@gmail.com | thibaut.leroux@gmail.com | 07 37 82 06 30 | 02 88 74 22 93 | 541, boulevard Matthieu Vasseur | 6, rue Alix Chartier |
| 325 | 739 | 0.715305 | MEDIUM | 0.920436 | 1.000000 | 0.000000 | 0.000000 | 0.260870 | Ayoub Ouahbi | Ayoub Ouahbi | ayoub.ouahbi@menara.ma | ayoub.ouahbi@laposte.net | 06 63 72 21 47 | 06 86 62 86 13 | 2, rue Sébastien Lejeune | 46, rue Audrey Toussaint |
| 341 | 616 | 0.700586 | MEDIUM | 0.915478 | 0.857143 | 0.000000 | 0.000000 | 0.454545 | Khalid Bennani | Khalid Benali | khalid.bennani@yahoo.fr | khalid.benali@outlook.fr | 06 99 28 16 25 | 07 02 73 97 39 | 25, chemin Éric Regnier | 34, chemin Martins |
| 346 | 504 | 0.707470 | MEDIUM | 0.909275 | 1.000000 | 0.000000 | 0.000000 | 0.238095 | Fatima Fassi | Fatima Fassi | fatima.fassi@yahoo.fr | fatima.fassi@gmail.com | 06 80 69 02 48 | 02 06 67 54 61 | 93, chemin Alex Turpin | 7, rue de Vidal |
| 348 | 574 | 0.717519 | MEDIUM | 0.914615 | 1.000000 | 0.000000 | 0.000000 | 0.375000 | Fatima Benali | Fatima Benali | fatima.benali@laposte.net | fatima.benali@hotmail.fr | 06 20 12 31 84 | 07 03 71 35 28 | avenue de Samson | rue Delattre |
| 362 | 544 | 0.729566 | MEDIUM | 0.930229 | 1.000000 | 0.000000 | 0.000000 | 0.428571 | Ayoub Benali | Ayoub Benali | ayoub.benali@outlook.fr | ayoub.benali@mail.ma | 07 13 09 43 21 | +212625136224 | 24, rue de Morin | 82, boulevard de Marty |
| 366 | 510 | 0.718854 | MEDIUM | 0.915682 | 1.000000 | 0.000000 | 0.000000 | 0.388889 | Nadia Chakir | Nadia Chakir | nadia.chakir@outlook.fr | nadia.chakir@gmail.com | 07 11 37 84 80 | 07 62 38 32 71 | 3, rue Marc Coste | 8, rue de Goncalves |
| 366 | 661 | 0.717005 | MEDIUM | 0.924175 | 1.000000 | 0.000000 | 0.000000 | 0.250000 | Nadia Chakir | Nadia Chakir | nadia.chakir@outlook.fr | nadia.chakir@hotmail.fr | 07 11 37 84 80 | 06 85 49 34 19 | 3, rue Marc Coste | 68, avenue Cécile Lambert |
| 369 | 536 | 0.736487 | MEDIUM | 0.939978 | 1.000000 | 0.000000 | 0.000000 | 0.450000 | Fatima Daoudi | Fatima Daoudi | fatima.daoudi@menara.ma | fatima.daoudi@laposte.net | 06 10 85 44 69 | 06 01 05 74 88 | 9, chemin de Vincent | 6, chemin Roger Marin |
| 369 | 733 | 0.728494 | MEDIUM | 0.933854 | 1.000000 | 0.000000 | 0.000000 | 0.363636 | Fatima Daoudi | Fatima Daoudi | fatima.daoudi@menara.ma | fatima.daoudi2@menara.ma | 06 10 85 44 69 | 06 64 72 08 12 | 9, chemin de Vincent | 38, boulevard de Pineau |
| 398 | 741 | 0.718025 | MEDIUM | 0.930042 | 1.000000 | 0.000000 | 0.000000 | 0.200000 | Zakaria Ezzahraoui | Zakaria Ezzahraoui | zakaria.ezzahraoui@hotmail.fr | zakaria.ezzahraoui@menara.ma | 04 18 40 91 23 | 07 15 29 54 92 | chemin Jourdan | 24, avenue de Maurice |
| 433 | 591 | 0.713129 | MEDIUM | 0.924660 | 1.000000 | 0.000000 | 0.000000 | 0.166667 | Nour Benjelloun | Nour Benjelloun | nour.benjelloun@mail.ma | nour.benjelloun2@mail.ma | 09 27 25 26 79 | +33291931511 | boulevard Jean | 499, chemin de Paul |
| 443 | 717 | 0.725435 | MEDIUM | 0.942392 | 1.000000 | 0.000000 | 0.000000 | 0.200000 | Khalid Benjelloun | Khalid Benjelloun | khalid.benjelloun@mail.ma | khalid.benjelloun@gmail.com | 07 76 06 99 80 | 02 25 23 48 37 | avenue Diaz | 32, rue Joseph De Oliveira |
| 475 | 790 | 0.720879 | MEDIUM | 0.932021 | 1.000000 | 0.000000 | 0.000000 | 0.233333 | Mehdi Chakir | Mehdi Chakir | mehdi.chakir@yahoo.fr | mehdi.chakir2@yahoo.fr | +212 6 80 65 05 73 | 03 95 46 55 36 | 21, chemin Fischer | 24, boulevard Bernadette Becker |
| 479 | 691 | 0.716469 | MEDIUM | 0.923282 | 1.000000 | 0.000000 | 0.000000 | 0.250000 | Thérèse Roger | Thérèse Roger | therese.roger@laposte.net | therese.roger@gmail.com | 06 13 02 25 66 | 07 27 16 45 37 | avenue Frédérique Bouvet | 17, boulevard Renault |
| 510 | 661 | 0.740563 | MEDIUM | 0.959966 | 1.000000 | 0.000000 | 0.000000 | 0.291667 | Nadia Chakir | Nadia Chakir | nadia.chakir@gmail.com | nadia.chakir@hotmail.fr | 07 62 38 32 71 | 06 85 49 34 19 | 8, rue de Goncalves | 68, avenue Cécile Lambert |
| 536 | 733 | 0.704780 | MEDIUM | 0.913270 | 1.000000 | 0.000000 | 0.000000 | 0.136364 | Fatima Daoudi | Fatima Daoudi | fatima.daoudi@laposte.net | fatima.daoudi2@menara.ma | 06 01 05 74 88 | 06 64 72 08 12 | 6, chemin Roger Marin | 38, boulevard de Pineau |
| 544 | 700 | 0.714172 | MEDIUM | 0.950971 | 0.846154 | 0.000000 | 0.000000 | 0.333333 | Ayoub Benali | Ayoub Bennani | ayoub.benali@mail.ma | ayoub.bennani@gmail.com | +212625136224 | 06 63 19 26 66 | 82, boulevard de Marty | 77, avenue de Pires |
| 556 | 719 | 0.718703 | MEDIUM | 0.925909 | 1.000000 | 0.000000 | 0.000000 | 0.263158 | Imane Berrada | Imane Berrada | imane.berrada@outlook.fr | imane.berrada@hotmail.fr | 06 93 09 92 41 | 04 15 83 85 36 | 95, rue Zoé Descamps | rue Marie Goncalves |
| 606 | 752 | 0.711481 | MEDIUM | 0.920176 | 1.000000 | 0.000000 | 0.000000 | 0.187500 | Ayoub Berrada | Ayoub Berrada | ayoub.berrada@hotmail.fr | ayoub.berrada2@hotmail.fr | 07 98 00 14 87 | 06 68 41 04 58 | 90, rue de Lenoir | 15, chemin Mary |
| 672 | 784 | 0.714805 | MEDIUM | 0.928185 | 1.000000 | 0.000000 | 0.000000 | 0.157895 | Zakaria Kabbaj | Zakaria Kabbaj | zakaria.kabbaj@laposte.net | zakaria.kabbaj@outlook.fr | 09 86 51 41 15 | 06 03 37 33 30 | 37, avenue Brunel | 519, boulevard Weber |
| 706 | 763 | 0.724014 | MEDIUM | 0.940664 | 1.000000 | 0.000000 | 0.000000 | 0.192308 | Salma Bennani | Salma Bennani | salma.bennani@laposte.net | salma.bennani@hotmail.fr | 05 16 56 33 47 | 06 39 59 62 71 | 47, rue Aubry | 25, boulevard de Chevallier |
| 806 | 903 | 0.721320 | MEDIUM | 0.937494 | 1.000000 | 0.000000 | 0.000000 | 0.176471 | Ezzahraoui Zakaria | Ezzahraoui Zakaria | zakaria.ezzahraoui@hotmail.com | zakaria.ezzahraoui@menara.net | +33418409123 | +212715295492 | Ch. Jourdan | 24, avenue Maurice |

## 4. Signal-level analysis

Means are computed over TP (136), FP (59), FN (14) and TN (32,608) at the
current `0.70` decision threshold. Weighted contributions use the unchanged
production weights.

| Signal | TP mean | FP mean | FN mean | TN mean | TP weighted | FP weighted | TP-FP weighted gap |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| embeddingSimilarity (0.60) | 0.9742 | 0.9306 | 0.9858 | 0.8663 | 0.5845 | 0.5584 | +0.0261 |
| nameSimilarity (0.15) | 0.6816 | 0.9820 | 0.1881 | 0.2644 | 0.1022 | 0.1473 | -0.0451 |
| emailSimilarity (0.10) | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0000 | +0.0000 |
| phoneSimilarity (0.10) | 0.8382 | 0.0000 | 0.0000 | 0.0000 | 0.0838 | 0.0000 | +0.0838 |
| addressSimilarity (0.05) | 0.7918 | 0.2912 | 0.8017 | 0.2777 | 0.0396 | 0.0146 | +0.0250 |
| hybridScore | 0.8102 | 0.7202 | 0.6598 | 0.5733 | — | — | — |

Key observations:

- **Name similarity is anti-discriminative here.** FP mean name similarity is
  `0.9820`, higher than TP mean `0.6816`. Its weighted contribution *favours*
  false positives by `0.0451`.
- **Embedding similarity is high for both classes.** TP mean is `0.9742`, FP
  mean `0.9306`; the weighted TP advantage is only `0.0261`.
- **Phone similarity is the strongest deterministic discriminator.** TP mean
  is `0.8382`; every false positive has `0.0`.
- **Address similarity also separates the classes.** TP mean `0.7918` versus
  FP mean `0.2912`.
- **Email similarity cannot serve as a guardrail on this dataset.** It is
  `0.0` for all TP and all FP because the generated duplicates consistently
  vary the email domain/local part.

This reconciles the apparent contradiction in the earlier calibration report:
calibration sampled 300 mostly dissimilar negatives, so FP was zero at `0.70`;
the full candidate pipeline deliberately retrieves the nearest neighbours,
where repeated names plus similar addresses produce high scores.

The ambiguity is therefore not "name repetition alone". It is the combination
of:

1. a high embedding score driven partly by repeated name/address text,
2. a high name score that is not discriminative in this dataset, and
3. no corroborating email or phone evidence and only weak address evidence.

The embedding input is built from name, email, phone, address and city in a
fixed order (`TextRepresentationBuilder`), so repeated names can directly
inflate semantic similarity for otherwise distinct customers.

## 5. Strategy comparison

All strategies below are offline evaluations. No production code or
configuration was changed.

- **A — Current:** `hybridScore >= 0.70`
- **B — Higher threshold:** `hybridScore >= 0.75`
- **C — Higher threshold:** `hybridScore >= 0.76`
- **D — Multi-signal guardrail:**
  `hybridScore >= 0.70 AND (phoneSimilarity > 0 OR emailSimilarity > 0 OR addressSimilarity >= t)`

| Strategy | TP | FP | FN | TN | Precision | Recall | F1 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| A — Current threshold 0.70 | 136 | 59 | 14 | 32608 | 0.6974 | 0.9067 | 0.7884 |
| B — Threshold 0.75 | 113 | 1 | 37 | 32666 | 0.9912 | 0.7533 | 0.8561 |
| C — Threshold 0.76 | 95 | 0 | 55 | 32667 | 1.0000 | 0.6333 | 0.7755 |
| D — Guardrail 0.70 + address >= 0.2 | 136 | 44 | 14 | 32623 | 0.7556 | 0.9067 | 0.8242 |
| D — Guardrail 0.70 + address >= 0.3 | 136 | 19 | 14 | 32648 | 0.8774 | 0.9067 | 0.8918 |
| D — Guardrail 0.70 + address >= 0.4 | 136 | 11 | 14 | 32656 | 0.9252 | 0.9067 | 0.9158 |
| D — Guardrail 0.70 + address >= 0.5 | 135 | 4 | 15 | 32663 | 0.9712 | 0.9000 | 0.9343 |
| D — Guardrail 0.70 + address >= 0.6 | 133 | 3 | 17 | 32664 | 0.9779 | 0.8867 | 0.9301 |
| D — Guardrail 0.70 + address >= 0.7 | 129 | 0 | 21 | 32667 | 1.0000 | 0.8600 | 0.9247 |
| D — Guardrail 0.70 + address >= 0.8 | 126 | 0 | 24 | 32667 | 1.0000 | 0.8400 | 0.9130 |
| D — Guardrail 0.70 + address >= 0.9 | 116 | 0 | 34 | 32667 | 1.0000 | 0.7733 | 0.8722 |

Additional guardrail diagnostics at `hybridScore >= 0.70`:

| Guardrail | TP | FP | FN | Precision | Recall | F1 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `phoneSimilarity > 0` only | 114 | 0 | 36 | 1.0000 | 0.7600 | 0.8636 |
| `emailSimilarity > 0` only | 0 | 0 | 150 | 0.0000 | 0.0000 | 0.0000 |
| `addressSimilarity >= 0.50` only | 135 | 4 | 15 | 0.9712 | 0.9000 | 0.9343 |
| `addressSimilarity >= 0.70` only | 110 | 0 | 40 | 1.0000 | 0.7333 | 0.8462 |
| `phone > 0 OR address >= 0.50` | 135 | 4 | 15 | 0.9712 | 0.9000 | 0.9343 |
| `phone > 0 OR address >= 0.70` | 129 | 0 | 21 | 1.0000 | 0.8600 | 0.9247 |
| `phone > 0 OR email > 0 OR address >= 0.70` | 129 | 0 | 21 | 1.0000 | 0.8600 | 0.9247 |

Interpretation:

- Strategy D with address threshold `0.50` has the highest F1 (`0.9343`) but
  still allows 4 false positives.
- Strategy D with address threshold `0.70` is the first tested guardrail with
  zero false positives while retaining 129/150 positives.
- Strategy C removes all false positives but sacrifices much more recall
  (95/150) than the guardrail.
- Adding `emailSimilarity > 0` to the guardrail changes nothing on this
  dataset, but is harmless and may help on future data.

## 6. Dataset quality findings

`datasets/customers.csv` was inspected but not modified. Its SHA-256 is
`01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52`, matching
`datasets/README.md`.

| Population | Field | Distinct values | Repeated values | Rows in repeated groups | Largest group |
| --- | --- | ---: | ---: | ---: | ---: |
| 800 non-seed | full_name | 756 | 34 | 78 | 4 |
| 800 non-seed | email | 800 | 0 | 0 | 1 |
| 800 non-seed | phone | 800 | 0 | 0 | 1 |
| 800 non-seed | address | 800 | 0 | 0 | 1 |
| 950 all | full_name | 905 | 35 | 80 | 4 |
| 950 all | email | 950 | 0 | 0 | 1 |
| 950 all | phone | 950 | 0 | 0 | 1 |
| 950 all | address | 950 | 0 | 0 | 1 |

Among the 800 non-seed customers there are **56 unordered same-name pairs**.
For all 56, email, phone and address differ. This is expected from a Faker
generator with a limited Moroccan name pool and no `full_name` uniqueness rule,
while emails, phones and addresses were generated uniquely.

Assessment:

- The repeated names are **partly realistic**: real customer populations do
  contain homonyms.
- They are also a **dataset weakness for precision evaluation**: the generator
  creates many high-text-similarity negatives that the ground truth marks as
  distinct, but it does not provide manually adjudicated non-duplicate labels
  for them.
- The issue is not purely unrealistic data. It exposes a real production risk:
  name and address text alone can make distinct people look similar.
- No dataset change was made.

## 7. Recommended decision rule

**Investigation 5 option B — safe only with an additional guardrail**,
conditional on independent validation before implementation. This is not the
same "B" as Strategy B above, which is the `0.75` score threshold.

Recommended rule (not implemented):

```text
hybridScore >= 0.70
AND
(
    phoneSimilarity > 0
    OR emailSimilarity > 0
    OR addressSimilarity >= 0.70
)
```

Expected metrics on the current dataset:

| Metric | Current A | Recommended guardrail | Higher threshold C |
| --- | ---: | ---: | ---: |
| TP | 136 | 129 | 95 |
| FP | 59 | 0 | 0 |
| FN | 14 | 21 | 55 |
| Precision | 0.6974 | 1.0000 | 1.0000 |
| Recall | 0.9067 | 0.8600 | 0.6333 |
| F1 | 0.7884 | 0.9247 | 0.7755 |

The current `0.70` rule alone is **not safe to persist** because it admits 59
false positives. Raising the score threshold alone is safe on this dataset but
costs 41 additional true positives versus the guardrail.

## 8. Why the recommendation is safer

- It keeps the approved weights, HIGH/MEDIUM bands, model, embeddings and
  `0.70` decision threshold unchanged.
- It blocks the dominant failure mode: high name/embedding similarity with no
  phone, no email and weak address evidence.
- Phone similarity is present in 84% of true positives and 0% of false
  positives; the OR branch preserves most true positives.
- Address `>= 0.70` recovers additional true positives that lack phone
  evidence while excluding all observed false positives.
- Compared with current behavior, it trades 7 additional false negatives for
  removal of 59 false positives and a F1 increase from `0.7884` to `0.9247`.
- Compared with threshold `0.76`, it recovers 34 more true positives at the
  same zero false-positive count.

Caveat: the address cut-off was selected from this dataset's threshold grid.
It should be confirmed on independent data before becoming production policy;
otherwise it risks overfitting these synthetic collisions.

## 9. Exact next implementation step

After explicit approval, and still inside Phase 6.4:

1. Add a separate, opt-in guardrail to the persistence decision evaluator, for
   example `app.duplicate.persistence.guardrail.enabled` and
   `app.duplicate.persistence.guardrail.address-min-similarity=0.70`.
2. Do **not** modify scoring weights, HIGH/MEDIUM bands, the `0.70` decision
   threshold, topK, minSimilarity, model, embeddings, customers or Flyway.
3. Add unit tests for the guardrail and a read-only dry-run test proving
   TP `129`, FP `0`, FN `21` on this dataset.
4. Rerun the real dry-run and require `acceptable=YES` before any persistence.
5. Only then, if separately approved, execute controlled persistence and
   idempotency verification.

No implementation of that step was performed in this investigation.

## 10. Files changed

This investigation changed only documentation/evidence:

- `docs/duplicate-decision-analysis.md` (new)
- `docs/duplicate-decision-analysis-evidence/duplicate-decision-candidates.json` (new)
- `docs/duplicate-decision-analysis-evidence/duplicate-decision-analysis.json` (new)
- `docs/duplicate-decision-analysis-evidence/duplicate-decision-false-positives.csv` (new)
- `docs/duplicate-decision-analysis-evidence/false-positives-table.md` (new)

No production Java code, production configuration, dataset, migration or
database row was changed in this phase.

## 11. Validation

| Check | Result |
| --- | --- |
| `./mvnw -B clean test` | BUILD SUCCESS; 182 tests, 0 failures, 0 errors, 1 skipped |
| `./mvnw -B -DskipTests package` | BUILD SUCCESS |
| `GET /api/health` | HTTP 200, `status=UP`, `database=UP`, Flyway 6 |
| `GET /actuator/health` | HTTP 200, `status=UP` |
| `GET /api/embeddings/stats` | HTTP 200, model `nomic-embed-text`, 768 dimensions, 950/950 active embeddings, 950 total embeddings |
| `GET /api/duplicates` | HTTP 200, empty page, `totalElements=0` |
| Customers | 950 |
| Active embeddings | 950 |
| duplicate_pairs | 0 |
| duplicate_reviews | 0 |
| Flyway | V6 |
| Dataset checksum | unchanged, matches README |
| Persistence executed | NO |

## 12. Strict stop confirmations

- Production thresholds modified: **NO**
- Production weights modified: **NO**
- Phase 6.2 alternative threshold `0.60` adopted: **NO**
- Weight configuration B adopted: **NO**
- Duplicate pairs persisted: **NO**
- Customers modified: **NO**
- Embeddings regenerated: **NO**
- Embedding model changed: **NO**
- Flyway migration created or applied: **NO**
- Applied migrations modified: **NO**
- `original_id` used for production decision logic: **NO**
- `original_id` used for evaluation only: **YES**
- Dataset modified: **NO**
- Merge/review/frontend implemented: **NO**
- Phase 6.5 started: **NO**
