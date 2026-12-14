# Product and brand artwork

Every image here ships inside the APK; the products screen reads no image over the
network. The files are the same artwork the website serves from
`dashboard-website/public/product-logos/` and `public/brand-logos/`, resized for the
56-72dp tiles the app draws them in (long side 384px for product photos, 256px for
brand marks) and re-encoded as WebP: 1,320 KB in total instead of 2,453 KB.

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
