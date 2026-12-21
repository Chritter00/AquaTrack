package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.remote.ExternalSpeciesImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalSpeciesImporterTest {

    @Test
    fun normalizesUrlsAndPrependsHttpsWhenMissing() {
        assertEquals(
            "https://database.lilyichthyology.com/fish/141/",
            ExternalSpeciesImporter.normalizeUrl("database.lilyichthyology.com/fish/141/")
        )
        assertEquals(
            "http://example.com/fish/1",
            ExternalSpeciesImporter.normalizeUrl("  http://example.com/fish/1  ")
        )
        assertNull(ExternalSpeciesImporter.normalizeUrl(""))
        assertNull(ExternalSpeciesImporter.normalizeUrl("file:///etc/passwd"))
        assertNull(ExternalSpeciesImporter.normalizeUrl("not a url"))
        assertNull(ExternalSpeciesImporter.normalizeUrl("localhost"))
    }

    @Test
    fun parsesMetricTableProfileWithRelativeOgImageAndCelsiusConversion() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Neon Blue Rasbora - Lily Ichthyology</title>
              <meta property="og:site_name" content="Lily Ichthyology" />
              <meta property="og:image" content="/media/fish/sundadanio.jpg" />
            </head>
            <body>
              <main>
                <h1>Neon Blue Rasbora</h1>
                <p><em>Sundadanio axelrodi</em> is a tiny peaceful schooling fish native to peat swamps.</p>
                <table>
                  <tr><th>Scientific Name</th><td>Sundadanio axelrodi</td></tr>
                  <tr><th>Max Size</th><td>2.5 cm</td></tr>
                  <tr><th>Temperature</th><td>22 - 26 °C</td></tr>
                  <tr><th>pH</th><td>5.0 – 6.8</td></tr>
                  <tr><th>GH</th><td>1 - 5 dGH</td></tr>
                  <tr><th>KH</th><td>0 - 2 dKH</td></tr>
                  <tr><th>Minimum Tank Size</th><td>10 gallons</td></tr>
                  <tr><th>Diet</th><td>Micropredator; finely crushed flakes and baby brine shrimp</td></tr>
                  <tr><th>Temperament</th><td>Peaceful, best kept in groups of 8+</td></tr>
                  <tr><th>Care Notes</th><td>Thrives in dim blackwater aquariums with floating plants and botanicals.</td></tr>
                </table>
              </main>
            </body>
            </html>
        """.trimIndent()

        val draft = ExternalSpeciesImporter.parseHtml(
            html = html,
            baseUrl = "https://database.lilyichthyology.com/fish/141/"
        )

        assertEquals("Neon Blue Rasbora", draft.commonName)
        assertEquals("Sundadanio axelrodi", draft.scientificName)
        assertEquals("https://database.lilyichthyology.com/media/fish/sundadanio.jpg", draft.imageUrl)
        assertEquals(2.5, draft.maxSizeCm!!, 0.05)
        assertEquals(1.0, draft.maxSizeIn!!, 0.05)
        assertEquals(71.6, draft.minTempF!!, 0.1)
        assertEquals(78.8, draft.maxTempF!!, 0.1)
        assertEquals(5.0, draft.minPh!!, 0.05)
        assertEquals(6.8, draft.maxPh!!, 0.05)
        assertEquals(1.0, draft.minGh!!, 0.05)
        assertEquals(5.0, draft.maxGh!!, 0.05)
        assertEquals(0.0, draft.minKh!!, 0.05)
        assertEquals(2.0, draft.maxKh!!, 0.05)
        assertEquals(10.0, draft.minTankGallons!!, 0.05)
        assertEquals("Micropredator; finely crushed flakes and baby brine shrimp", draft.diet)
        assertEquals("Peaceful, best kept in groups of 8+", draft.temperament)
        assertEquals(
            "Thrives in dim blackwater aquariums with floating plants and botanicals.",
            draft.careNotes
        )
    }

    @Test
    fun parsesImperialAndPpmAndLitersWithFallbackContentImage() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Celestial Pearl Danio | Aquarium Profile</title>
            </head>
            <body>
              <article>
                <h1>Celestial Pearl Danio (Danio margaritatus)</h1>
                <img src="/static/logo.png" width="200" height="60" />
                <img src="/static/icon.svg" width="32" height="32" />
                <img src="/images/cpd-adult.webp" width="800" height="533" />
                <p>Maximum adult length: 0.8 - 1.0 in. Water temp: 72-76 °F. pH: 6.5 to 7.5.
                   GH: 50-150 ppm. KH: 35-100 ppm. Minimum aquarium: 40 L.</p>
                <p>A shy nano species that appreciates dense planting and calm tankmates in mature aquariums.</p>
              </article>
            </body>
            </html>
        """.trimIndent()

        val draft = ExternalSpeciesImporter.parseHtml(
            html = html,
            baseUrl = "https://example-aquatics.org/species/cpd"
        )

        assertEquals("Celestial Pearl Danio", draft.commonName)
        assertEquals("Danio margaritatus", draft.scientificName)
        assertEquals("https://example-aquatics.org/images/cpd-adult.webp", draft.imageUrl)
        assertEquals(1.0, draft.maxSizeIn!!, 0.05)
        assertEquals(2.5, draft.maxSizeCm!!, 0.05)
        assertEquals(72.0, draft.minTempF!!, 0.1)
        assertEquals(76.0, draft.maxTempF!!, 0.1)
        assertEquals(6.5, draft.minPh!!, 0.05)
        assertEquals(7.5, draft.maxPh!!, 0.05)
        assertNotNull(draft.minGh)
        assertEquals(2.8, draft.minGh!!, 0.1)
        assertEquals(8.4, draft.maxGh!!, 0.1)
        assertEquals(2.0, draft.minKh!!, 0.1)
        assertEquals(5.6, draft.maxKh!!, 0.1)
        assertEquals(10.6, draft.minTankGallons!!, 0.1)
        assertEquals(
            "A shy nano species that appreciates dense planting and calm tankmates in mature aquariums.",
            draft.careNotes
        )
        assertEquals(emptyList<String>(), draft.missingRequiredFields)
    }

    @Test
    fun parsesRealLilyIchthyologyFish141Structure() {
        val html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <title>Lily Ichthyology Database</title>
            </head>
            <body>
              <header>
                <a href="/"><h1>LILY ICHTHYOLOGY</h1></a>
              </header>
              <div class="container">
                <nav aria-label="breadcrumb">
                  <ol class="breadcrumb">
                    <li class="breadcrumb-item"><a href="/">Fish Database</a></li>
                    <li class="breadcrumb-item"><a href="/fish/family/32/">Callichthyidae</a></li>
                    <li class="breadcrumb-item active" aria-current="page">Corydoras venezuelanus</li>
                  </ol>
                </nav>

                <h1>Corydoras venezuelanus <span class="badge p-2 least-concern">Least Concern</span></h1>
                <h5 class="common">Orange Venezuelan Corydoras</h5>

                <div class="card">
                  <div class="card-header"><h5 class="card-title">Family</h5></div>
                  <div class="card-body"><p class="card-text">Callichthyidae</p></div>
                </div>
                <div class="card">
                  <div class="card-header"><h5 class="card-title">Genus</h5></div>
                  <div class="card-body"><p class="card-text">Corydoras</p></div>
                </div>
                <div class="card">
                  <div class="card-header">
                    <h5 class="card-title">Size</h5>
                    <div class="vote-button-display"><i class="bi-star-fill"></i> 0</div>
                  </div>
                  <div class="card-body">
                    <p class="card-text"><CM>6.35 cm</CM> <br>Adult males are typically 2"-2.5"</p>
                    <p class="card-text-org" style="display: none;"><CM>6.35 cm</CM></p>
                  </div>
                </div>
                <div class="card">
                  <div class="card-header">
                    <h5 class="card-title">Tank Size</h5>
                    <div class="vote-button-display"><i class="bi-star-fill"></i> 0</div>
                  </div>
                  <div class="card-body">
                    <p class="card-text"><L>56.78 L</L> <br><CM>60.96 cm</CM> x <CM>30.48 cm</CM></p>
                  </div>
                </div>
                <div class="card">
                  <div class="card-header">
                    <h5 class="card-title">Temperature</h5>
                    <div class="vote-button-display"><i class="bi-star-fill"></i> 0</div>
                  </div>
                  <div class="card-body">
                    <p class="card-text"><C>22.2 C</C> - <C>27.8 C</C></p>
                    <p class="card-text-org" style="display: none;"><C>22.2 C</C> - <C>27.8 C</C></p>
                  </div>
                </div>
                <div class="card">
                  <div class="card-header">
                    <h5 class="card-title">Parameters</h5>
                    <div class="vote-button-display"><i class="bi-star-fill"></i> 0</div>
                  </div>
                  <div class="card-body">
                    <p class="card-text">pH:  6.0 - 7.5.  Softer water is preferred.<br>KH:  2 - 15 dKH<br>Minimum tank size:  15 gallons for a school of 6</p>
                  </div>
                </div>
                <div class="card">
                  <div class="card-header"><h5 class="card-title">Other Information</h5></div>
                  <div class="card-body">
                    <p class="card-text">The Orange Venezuelan Cory Catfish is a vibrant geographic variant of the Bronze Cory.</p>
                  </div>
                </div>

                <div class="slideshow-container">
                  <div class="mySlides">
                    <img src="/media/fish_images/Orange-Venezuelan-Cory.jpg" class="img-fluid mx-auto d-block">
                  </div>
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()

        val draft = ExternalSpeciesImporter.parseHtml(
            html = html,
            baseUrl = "https://database.lilyichthyology.com/fish/141/"
        )

        assertEquals("Orange Venezuelan Corydoras", draft.commonName)
        assertEquals("Corydoras venezuelanus", draft.scientificName)
        assertEquals(
            "https://database.lilyichthyology.com/media/fish_images/Orange-Venezuelan-Cory.jpg",
            draft.imageUrl
        )
        assertEquals(6.4, draft.maxSizeCm!!, 0.05)
        assertEquals(2.5, draft.maxSizeIn!!, 0.05)
        assertEquals(72.0, draft.minTempF!!, 0.01)
        assertEquals(82.0, draft.maxTempF!!, 0.01)
        assertEquals(6.0, draft.minPh!!, 0.05)
        assertEquals(7.5, draft.maxPh!!, 0.05)
        assertNull(draft.minGh)
        assertNull(draft.maxGh)
        assertEquals(2.0, draft.minKh!!, 0.05)
        assertEquals(15.0, draft.maxKh!!, 0.05)
        assertEquals(15.0, draft.minTankGallons!!, 0.05)
        assertEquals(emptyList<String>(), draft.missingRequiredFields)
    }

    @Test
    fun parsesLilyIchthyologyCommonFirstWithItalicSubtitleDegreeSymbolAndPpmHardness() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Orange Venezuelan Corydoras | Lily Ichthyology Database</title>
              <meta property="og:site_name" content="Lily Ichthyology Database" />
            </head>
            <body>
              <header><h1>LILY ICHTHYOLOGY</h1></header>
              <main>
                <h1>Orange Venezuelan Corydoras</h1>
                <p class="subtitle"><em>Corydoras venezuelanus</em></p>
                <div class="header-image-div">
                  <img src="/media/fish_images/cory.jpg" />
                </div>
                <div class="card">
                  <div class="card-header"><h5 class="card-title">Temperature</h5></div>
                  <div class="card-body"><p class="card-text">22.2 °C – 27.8 °C</p></div>
                </div>
                <div class="card">
                  <div class="card-header"><h5 class="card-title">Parameters</h5></div>
                  <div class="card-body">
                    <p class="card-text">pH: 6.0 – 7.5<br>GH: 50 - 150 ppm<br>KH: 35 - 100 ppm</p>
                  </div>
                </div>
              </main>
            </body>
            </html>
        """.trimIndent()

        val draft = ExternalSpeciesImporter.parseHtml(
            html = html,
            baseUrl = "https://database.lilyichthyology.com/fish/141/"
        )

        assertEquals("Orange Venezuelan Corydoras", draft.commonName)
        assertEquals("Corydoras venezuelanus", draft.scientificName)
        assertEquals("https://database.lilyichthyology.com/media/fish_images/cory.jpg", draft.imageUrl)
        assertEquals(72.0, draft.minTempF!!, 0.01)
        assertEquals(82.0, draft.maxTempF!!, 0.01)
        assertEquals(6.0, draft.minPh!!, 0.05)
        assertEquals(7.5, draft.maxPh!!, 0.05)
        assertEquals(2.8, draft.minGh!!, 0.1)
        assertEquals(8.4, draft.maxGh!!, 0.1)
        assertEquals(2.0, draft.minKh!!, 0.1)
        assertEquals(5.6, draft.maxKh!!, 0.1)
        assertEquals(emptyList<String>(), draft.missingRequiredFields)
    }

    @Test
    fun parsesLilyIchthyologySpNameAndParenthesizedPhWithFahrenheitTemp() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Lily Ichthyology Database</title>
            </head>
            <body>
              <header><h1>LILY ICHTHYOLOGY</h1></header>
              <div class="container">
                <h1>Ancistrus Sp &#x27;Wabenmuster&#x27; <span class="badge not-evaluated">Not Evaluated</span></h1>
                <h5 class="common">Wabenmuster Honeycomb Bristlenose Pleco</h5>
                <div class="card">
                  <div class="card-header"><h5 class="card-title">Temperature</h5></div>
                  <div class="card-body"><p class="card-text">70 °F – 80 °F</p></div>
                </div>
                <div class="card">
                  <div class="card-header"><h5 class="card-title">Parameters</h5></div>
                  <div class="card-body"><p class="card-text">They tolerate pH (5.0-8.0) and moderate hardness.</p></div>
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()

        val draft = ExternalSpeciesImporter.parseHtml(
            html = html,
            baseUrl = "https://database.lilyichthyology.com/fish/142/"
        )

        assertEquals("Wabenmuster Honeycomb Bristlenose Pleco", draft.commonName)
        assertEquals("Ancistrus sp 'Wabenmuster'", draft.scientificName)
        assertEquals(70.0, draft.minTempF!!, 0.01)
        assertEquals(80.0, draft.maxTempF!!, 0.01)
        assertEquals(5.0, draft.minPh!!, 0.05)
        assertEquals(8.0, draft.maxPh!!, 0.05)
        assertEquals(emptyList<String>(), draft.missingRequiredFields)
    }

    @Test
    fun rejectsGenericSiteNameAndReportsMissingRequiredFields() {
        val siteOnlyHtml = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Lily Ichthyology Database</title>
              <meta property="og:site_name" content="Lily Ichthyology Database" />
            </head>
            <body>
              <header><h1>LILY ICHTHYOLOGY</h1></header>
              <div class="card">
                <div class="card-header"><h5 class="card-title">Parameters</h5></div>
                <div class="card-body"><p class="card-text">pH: 6.0 - 7.5</p></div>
              </div>
            </body>
            </html>
        """.trimIndent()

        val siteOnlyDraft = ExternalSpeciesImporter.parseHtml(
            html = siteOnlyHtml,
            baseUrl = "https://database.lilyichthyology.com/fish/999/"
        )
        assertEquals("", siteOnlyDraft.commonName)
        assertEquals("", siteOnlyDraft.scientificName)
        assertEquals(listOf("Common Name", "Scientific Name"), siteOnlyDraft.missingRequiredFields)

        val strippedTitleHtml = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Glass Bloodfin Tetra - Lily Ichthyology Database</title>
              <meta property="og:site_name" content="Lily Ichthyology Database" />
            </head>
            <body>
              <main>
                <p>pH: 6.2 - 7.4</p>
              </main>
            </body>
            </html>
        """.trimIndent()

        val strippedDraft = ExternalSpeciesImporter.parseHtml(
            html = strippedTitleHtml,
            baseUrl = "https://database.lilyichthyology.com/fish/888/"
        )
        assertEquals("Glass Bloodfin Tetra", strippedDraft.commonName)
        assertEquals("", strippedDraft.scientificName)
        assertEquals(listOf("Scientific Name"), strippedDraft.missingRequiredFields)
    }
}
