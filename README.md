# AYBOLIT / АЙБОЛИТ — pedestrian access to primary medical care

The name refers to Doctor Aybolit and his invitation to come for treatment: the study asks whether patients can actually reach the designated medical facility on foot.

Pilot, 2026-12-22. Java 17, Maven. This is **not a complete register of assigned patients or houses**. Only explicit public territorial address lists are included; individual attachment and clinical referral are not inferred. Unknown is not unreachable.

## Reproduce

`./reproduce.sh 16` assembles and verifies the pinned OSM and apartment-count snapshots, runs Maven tests, converts the PBF using Java/Osmosis and builds static PNG tile packs, details and manifest under `build/pages/`. The graph and apartment model derive from YOMGAQ/BARABUS, upstream SHAs in `data/upstream.json`. All calculation is Java. The initial address table snapshot contains only street/house, section, department, and source URL (no patient information).

Serve `jwebserver -p 8080 -d "$(pwd)"` from the repository root, open `http://localhost:8080/site/`. On GitHub Pages keep `site/` copied into `Eljah/yomgaq` at `aybolit/`; the precomputed assets are served from `Eljah/aybolit` Pages (gh-pages root). The workflow builds and pushes a gh-pages branch; users must configure Pages publishing for the branch. When changes are pushed with GITHUB_TOKEN, branch-based Pages may need a manual deployment or GitHub Pages Actions deployment per GitHub documentation.

## Evidence

- [Ministry of Health of Russia Order 132n, 27 Feb 2016](https://base.garant.ru/71360614/) — urban primary care location, 60 minutes on foot; no walking speed prescribed.
- [Order 202n, 14 Apr 2025](https://base.garant.ru/412107058/) — organization of adult primary care, effective 1 September 2025.
- [Ministry of Health of Tatarstan public address lookup](https://zdrav2.tatar.ru/) — identified, but unavailable to this environment during the research; no citywide data imported.
- [Hospital 7, polyclinic 1](https://emckzn.ru/departments/polyclinic-1), [polyclinic 2](https://emckzn.ru/departments/polyclinic-2), [March 2026 redistribution](https://emckzn.ru/pr/news/2451-vazhnaya-informatsiya).
- [City polyclinic 20, address table, 27 Jan 2026](https://poliklinika20kzn.ru/for-patients/find-your-district). Explicit house numbers for departments 1 and 3 (Sakharova 23) and department 2 (Lomzhinskaya 5) are used. The Voznesenskoye cabinet and locality-level entries are excluded pending exact branch mapping. Department locations: [1 and 3](https://poliklinika20kzn.ru/department/academicia-sakharova), [2](https://poliklinika20kzn.ru/sites/default/files/documents/5_naimenovanie_uchrezhdeniya_0.pdf).
- The infectious disease specialist scenario uses the notice on the polyclinic 1 site stating reception at polyclinic 2 from 5 August 2019. This is a published historical routing scenario, not a confirmation of current service.

## Limits

The pilot covers adult territorial therapy, not pediatrics or the entire specialist referral network. 60 minutes is evaluated at 2/3/4/5 km/h; time excludes waiting, elevation, signal delays, ice and indoor travel. Network disconnection is a result of the OSM model, not a proof that walking is impossible. Ambiguous/duplicate address keys and ranges not individually enumerated are excluded. We do not assign a home to its nearest clinic. Apartment weights are apartment equivalents, not residents; missing counts use one unit. Clinic ingress uses mapped entrance nodes where available and a building boundary approximation otherwise; the branch on Lomzhinskaya 5 uses the boundary nearest the mapped clinic POI in the annex. The multi-use hospital building at Chuykova 54 may require a dedicated clinic entrance survey. Address and map data need completeness and currency checks before regulatory conclusions.

- [Tatarstan Ministry of Health Order 2493, 28 Oct 2025](https://base.garant.ru/414268110/) and [Tatarstan Cabinet Resolution 826, 30 June 2026](https://base.garant.ru/414458659/) document endocrinology/diabetes referral routes and regional centres. These are candidates for subsequent specialty scenarios; the exact destinations/eligibility per origin branch have not yet been verified.

## Data needed for citywide calculation

Request current address lists for each adult and pediatric catchment: FIAS/GAR identifier, street, building number/corpus, institution and actual branch address, medical section, validity date. For each primary specialist, request referral lists mapping origin sections/clinics to destination branches (scope, rules, effective dates). No identities, insurance IDs or patient records needed.
