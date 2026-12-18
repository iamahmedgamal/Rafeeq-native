# Product and brand artwork

Every image here ships inside the APK; the products screen reads no image over the
network. The original product and brand artwork mirrors the website assets listed
below. Additional verified brand marks use the same tile sizing and are documented
in the source ledger. Product photos are sized for 56-72dp tiles (long side 384px),
brand marks for 256px, and stored as WebP.

Catalogue: 375 records. 143 carry their own product photo,
185 fall back to their brand mark, 47 have neither and show the
letter placeholder. A record never shows another product's picture.

## product-logos/ (98 files, 967 KB)

Named for the GTIN the record carries. Provenance for each file is the `source` page
of the record that uses it (the app shows that link on the product sheet, under
«المصدر»); the pack itself records no separate image URL. Source pages for the 143
records that carry a photo:

- www.buycott.com: 111
- world.openfoodfacts.org: 19
- gourmetegypt.com: 3
- barcode-list.com: 2
- myproduct.guru: 2
- www.inlanddistributors.com.au: 1
- mallbg.com: 1
- www.halalthai.or.th: 1
- www.ean1.de: 1
- hypergreentree.com: 1
- www.hyperone.com.eg: 1

One photo can serve several records of the same brand line (a 6-pack and a single
box often share the pack shot); 20 files are shared that way.

## marks/ (51 files for 53 brand names, 353 KB)

Exact brand only: a mark is attached to the brand name the catalogue uses, never
inferred from a parent company. Provenance and rights are the website's brand-logo
records (`dashboard-website/src/data/brandLogos*.js` and the source JSON files in
`public/brand-logos/`); the file name below is the site's file name.

| file | brand names in the catalogue | provenance | source |
|---|---|---|---|
| batch2-axe.webp | Axe | first-party | https://www.unilever.com/content-images/92ui5egz/production/7aae584d0c5a7eb1bb638e958dc5a763ffa9e5ab-1080x1080.svg?w=160&h=160&fit=crop&auto=format |
| batch2-dettol.webp | Dettol | first-party | https://www.reckitt.com/contact-us/media-assets/ |
| batch2-dina-farms.webp | Dina Farms | first-party | https://www.qalaaholdings.com/media/Qalaa%20Holding/Images/13052025063930-Dina-Final-Logo-2.png |
| batch2-eva.webp | EVA Cosmetics | first-party | https://eva-cosmetics.com/wp-content/uploads/2026/01/eva-logo-1.png |
| batch2-heinz.webp | Heinz | first-party | https://res.cloudinary.com/kraft-heinz-whats-cooking-ca/dxp-images/heinz/global/heinz-logo-black.png |
| batch2-kitkat.webp | KitKat | first-party | https://www.kitkat.com.au/sites/default/files/KITKAT%20LOGO_0.png |
| batch2-lifebuoy.webp | Lifebuoy | first-party | https://www.unilever.com/news/press-and-media/media-assets/ |
| batch2-pampers.webp | Pampers | first-party | https://images.ctfassets.net/pfeg73t23esw/7kSccXJcqkQ9i65rLfoiwN/41259ca8e5eda76d4aa1b07cd43662cd/Pampers_Logo_Revamp.svg?w=640&q=75 |
| batch2-signal.webp | Signal | first-party | https://www.unilever-arabia.com/content-images/92ui5egz/production/eaad95a8b8d4aeea8df298c06baf96f2f9cf33ff-1080x1080.jpg?w=160&h=160&fit=crop&auto=format |
| batch2-tiger.webp | Tiger | first-party | https://egyptfoodsgroup.com/wp-content/uploads/2026/07/tiger-core-2048x845.jpg |
| cocacola.webp | Coca-Cola | — | — |
| commons-7up.webp | 7Up | — | — |
| commons-aquafina.webp | Aquafina | — | — |
| commons-cheetos.webp | Cheetos | — | — |
| commons-dasani.webp | Dasani | — | — |
| commons-doritos.webp | Doritos | Wikimedia Commons | https://commons.wikimedia.org/wiki/File:Logo_Doritos.png |
| commons-dove.webp | Dove | Wikimedia Commons | https://commons.wikimedia.org/wiki/File:Dove-logo-2012.png |
| commons-fanta.webp | Fanta | — | — |
| commons-galaxy.webp | Galaxy | Wikimedia Commons | https://commons.wikimedia.org/wiki/File:Galaxy_chocolate_brand_logo.png |
| commons-knorr.webp | Knorr | — | — |
| commons-lipton.webp | Lipton | — | — |
| commons-lux.webp | Lux | Wikimedia Commons | https://commons.wikimedia.org/wiki/File:Lux_logo.jpg |
| commons-maggi.webp | Maggi | — | — |
| commons-mirinda.webp | Mirinda | — | — |
| commons-oreo.webp | Oreo | — | — |
| commons-persil.webp | Persil | — | — |
| commons-pringles.webp | Pringles | Wikimedia Commons | https://commons.wikimedia.org/wiki/File:Pringles_logo.png |
| commons-rexona.webp | Rexona | — | — |
| commons-snickers.webp | Snickers | — | — |
| commons-sprite.webp | Sprite | — | — |
| commons-sunsilk.webp | Sunsilk | Wikimedia Commons | https://commons.wikimedia.org/wiki/File:Sunsilk_(2022).png |
| commons-twix.webp | Twix | — | — |
| commons-vaseline.webp | Vaseline | — | — |
| company-abuauf.webp | Abu Auf | first-party | https://www.abuauf.com/images/logo_white.webp |
| company-bisco-misr.webp | Bisco Misr | first-party | https://www.armagroupeg.com/wp-content/uploads/2026/10/BiscoMisrLogo-copy-1.png |
| company-corona-chocolate.webp | Corona, Corona (chocolate) | first-party | https://www.corona.eg/wp-content/uploads/2026/11/corona-logo-red.webp |
| company-domty.webp | Domty | first-party | https://domty.org/wp-content/uploads/2026/05/Domty-Logo-White.png |
| company-edita.webp | Edita | first-party | https://edita.com.eg/wp-content/uploads/2026/03/30-year-logo.jpg |
| company-juhayna.webp | Juhayna | first-party | https://www.juhayna.com/app/uploads/2025/09/Footer.svg |
| company-lamar.webp | Lamar | first-party | https://lamaregypt.com/images/logo/logo@2x.png |
| company-obourland.webp | Obour Land | first-party | https://obourland.com/wp-content/uploads/2024/07/Asset-1obourland-1.png |
| company-richbake.webp | Rich Bake | first-party | https://richbake.com/wp-content/uploads/2022/11/RichBackLogo.png |
| company-spiro-spathis.webp | Spiro Spathis | first-party | https://www.spirospathis.com/wp-content/uploads/2026/06/Logo-Text-English-1.png |
| company-v7.webp | V7 | first-party | https://v7-benefits.com/wp-content/uploads/2025/03/logo.png |
| firstparty-cadbury.webp | Cadbury, Cadbury Dairy Milk | — | — |
| firstparty-danone.webp | Danone | first-party | https://www.danone.com/content/dam/corp/global/danonecom/danone-renew/logo/logo-danone_website-desktop.png |
| firstparty-lays.webp | Lay's | — | — |
| firstparty-loreal.webp | L'Oréal | — | — |
| firstparty-nescafe.webp | Nescafe | first-party | https://www.nescafe.com/us/sites/g/files/jgfbjl306/files/gdn_brand/visualasset_nesc_brandlogowhite-red_rgb.png |
| firstparty-omo.webp | Omo | first-party | https://www.omo.com/br/static/ef99eb91cebed18eb32585d874ebc875/8b9c2/omo-logo.png |
| firstparty-pepsi.webp | Pepsi | first-party | https://www.pepsi.com/prod/s3fs-public/2026-01/logo.png |

Trademark rights stay with their owners; identification is not endorsement and not a
reuse licence. Ten marks are light artwork on white (Cadbury, L'Oréal, Nescafé, OMO, Domty, Dina
Farms, EVA, Signal, Abu Auf, Edita); they are shipped as published, unmodified, and
the tile behind them is drawn dark so the mark stays visible.


## Additional marks (26 files)

These 26 exact-brand marks were added from official brand/company sites or Wikipedia pages. The source page and direct image URL are recorded below. Marks are resized only to fit within a 256px long side and encoded losslessly as WebP; transparent outer padding is trimmed where present, with colors and proportions preserved.

| file | catalogue brand | source page | logo asset URL | source type |
|---|---|---|---|---|
| firstparty-bounty.webp | Bounty | https://www.mars.com/our-brands/all-brands | https://www.mars.com/sites/g/files/dfsbuz106/files/styles/content_cards_340x340/public/2025-05/Bounty.png?v=2b0736c3&itok=MxudfsCy | Official brand/company site |
| commons-cerelac.webp | Cerelac | https://en.wikipedia.org/wiki/Cerelac | https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c2/Cerelac_brand_logo.png/250px-Cerelac_brand_logo.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-clear.webp | Clear | https://en.wikipedia.org/wiki/File:Clear-logo.svg | https://upload.wikimedia.org/wikipedia/commons/thumb/3/36/Clear-logo.svg/960px-Clear-logo.svg.png | Wikipedia page |
| firstparty-clorox.webp | Clorox | https://www.thecloroxcompany.com/newsroom/media-resources/logo-gallery/ | https://www.thecloroxcompany.com/wp-content/uploads/2022/06/clorox@4x.png?width=330&height=330&fit=crop | Official brand/company site |
| commons-close-up.webp | Close Up | https://en.wikipedia.org/wiki/Close-Up_(toothpaste) | https://thumb.wikimedia.org/wikipedia/commons/thumb/d/da/Close-Up_logo.svg/250px-Close-Up_logo.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-coffee-mate.webp | Coffee-mate | https://en.wikipedia.org/wiki/Coffee-Mate | https://thumb.wikimedia.org/wikipedia/en/thumb/5/5b/Coffee_Mate_logo.svg/250px-Coffee_Mate_logo.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-evian.webp | Evian | https://en.wikipedia.org/wiki/Evian | https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3e/Evian_2023_logo.svg/250px-Evian_2023_logo.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| firstparty-isis.webp | Isis | https://sekem.com/en/economy/sekem-companies/ | http://sekem.com/wp-content/uploads/2016/09/ISIS-Organic.jpg | Official brand/company site |
| firstparty-molto.webp | Molto | https://edita.com.eg/our-brands/molto/ | https://edita.com.eg/wp-content/uploads/2020/09/molto-logo-new.png | Official brand/company site |
| commons-nesquik.webp | Nesquik | https://en.wikipedia.org/wiki/Nesquik | https://thumb.wikimedia.org/wikipedia/commons/thumb/f/f5/Nesquik_logo_2023.svg/250px-Nesquik_logo_2023.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-nestle-pure-life.webp | Nestlé Pure Life | https://en.wikipedia.org/wiki/Nestl%C3%A9_Pure_Life | https://upload.wikimedia.org/wikipedia/en/9/90/Pure_Life_logo.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail_unscaled | Wikipedia page |
| commons-nido.webp | Nido | https://en.wikipedia.org/wiki/Nido_(brand) | https://thumb.wikimedia.org/wikipedia/en/thumb/e/e4/Nestle_Nido_logo.svg/250px-Nestle_Nido_logo.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-nivea.webp | Nivea | https://en.wikipedia.org/wiki/Nivea | https://thumb.wikimedia.org/wikipedia/commons/thumb/d/d3/NIVEA_logo_2021.svg/250px-NIVEA_logo_2021.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-nutella.webp | Nutella | https://en.wikipedia.org/wiki/Nutella | https://thumb.wikimedia.org/wikipedia/commons/thumb/8/8a/Logo_Nutella.svg/250px-Logo_Nutella.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| firstparty-panda.webp | Panda | https://www.arabdairy.com/panda-brand.html | https://www.arabdairy.com/assets/brands/assets/panda.webp | Official brand/company site |
| firstparty-pril.webp | Pril | https://www.henkel.com/our-businesses/pril-27222 | https://www.henkel.com/resource/image/27228/1x1/1000/1000/5efa0ccb64c3f159e42967930f2549a4/E08DD5F6BE5D54FC4B3F9DEE782D239D/pril-logo.webp | Official brand/company site |
| commons-quaker.webp | Quaker | https://en.wikipedia.org/wiki/Quaker_Oats_Company | https://thumb.wikimedia.org/wikipedia/en/thumb/5/5d/Quaker_Oats_logo_2017.png/250px-Quaker_Oats_logo_2017.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-quality-street.webp | Quality Street | https://en.wikipedia.org/wiki/Quality_Street_(confectionery) | https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c9/Qualitystreet_brand_logo.png/250px-Qualitystreet_brand_logo.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-red-bull.webp | Red Bull | https://en.wikipedia.org/wiki/Red_Bull | https://thumb.wikimedia.org/wikipedia/en/thumb/f/f5/RedBullEnergyDrink.svg/250px-RedBullEnergyDrink.svg.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| commons-tang.webp | Tang | https://en.wikipedia.org/wiki/Tang_(drink_mix) | https://thumb.wikimedia.org/wikipedia/en/thumb/6/61/Tang_drinkmix_logo.png/250px-Tang_drinkmix_logo.png?utm_source=en.wikipedia.org&utm_campaign=parser&utm_content=thumbnail | Wikipedia page |
| firstparty-tic-tac.webp | Tic Tac | https://www.ferrero.com/int/en/news-stories/media-assets | https://www.ferrero.com/int/sites/ferrero_int/files/styles/width_768/public/2023-06/tic-tac.png?t=1796891567 | Official brand/company site |
| firstparty-atyab.webp | Atyab | https://atyab-foods.com/en | https://atyab-foods.com/cdn/shop/files/Atyab_Logo_English.webp?v=1753105298&width=500 | Official brand/company site |
| firstparty-farm-frites.webp | Farm Frites | https://www.farmfrites.com/en-eg/ | https://www.farmfrites.com/static/logo.png | Official brand/company site |
| firstparty-hero.webp | Hero | https://hero-group.ch/en/hero-middle-east-africa | https://hero-group.ch/sites/default/files/styles/large/public/2022-05/Hero_Logo_NEW_200x100.png.webp?itok=8LW6fcB4 | Official brand/company site |
| firstparty-vitrac.webp | Vitrac | https://hero-group.ch/en/hero-middle-east-africa | https://hero-group.ch/sites/default/files/styles/large/public/2022-02/Vitrac%20logo%20200x100.png.webp?itok=pmi1JucE | Official brand/company site |
| firstparty-regina.webp | Regina | https://pastaregina.com/ | https://pastaregina.com/wp-content/uploads/2026/04/regina-pasta-logo.png | Official brand/company site |

Trademark rights remain with their owners. Identifying a mark does not imply endorsement or grant a reuse licence. These marks are shipped as sourced; no edits beyond transparent-padding trim where needed, resize, and lossless WebP encoding were made.


## Follow-up brand marks (9 files)

Nine additional marks use official company wordmarks or official package photos. Package images are only contained, trimmed, or padded to fit the tile; no logo was drawn or reconstructed. Each original page and direct asset URL is recorded in `brand-mark-sources.md`.

| file | catalogue brand | representation |
|---|---|---|
| official-birell.webp | Birell | Official can photo |
| official-elano.webp | Elano | Official standalone wordmark |
| official-fayrouz.webp | Fayrouz | Official can photo |
| official-fitness.webp | Fitness | Official standalone wordmark |
| official-hayat.webp | Hayat | Official bottle photo |
| official-imtenan.webp | Imtenan | Official product package photo |
| official-johnsons.webp | Johnson's | Official shampoo package photo |
| official-safi.webp | Safi | Official logo |
| official-yopolis.webp | Yopolis | Official yogurt-cup photo |

Baraka and Chipsy remain on the default tile because no official mark or package image was verified. “Nestlé Water” also remains on the default tile: the official catalogue item page identifies the product as Nestlé Pure Life, not a separate generic Nestlé Water brand mark. The exact-label findings are recorded in `brand-mark-sources.md`.
