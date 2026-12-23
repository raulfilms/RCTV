package com.nuvio.tv.core.voice

import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.domain.model.SportsTeam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RCTV (owner, 23 Dec 2026): what the remote's microphone understands, with the owner's examples. */
class VoiceCommandsTest {

    private fun play(target: String) = VoiceCommand(VoiceVerb.PLAY, target)
    private fun record(target: String) = VoiceCommand(VoiceVerb.RECORD, target)

    @Test
    fun goToPlayPutOnAndPonAllPutSomethingOn() {
        assertEquals(play("fox news"), VoiceCommands.parse("Go to Fox News"))
        assertEquals(play("fox news"), VoiceCommands.parse("play Fox News"))
        assertEquals(play("fox news"), VoiceCommands.parse("Pon Fox News"))
        assertEquals(play("nba tv"), VoiceCommands.parse("go to NBA TV"))
        assertEquals(play("espn"), VoiceCommands.parse("pon ESPN"))
        assertEquals(play("new orleans saints"), VoiceCommands.parse("put the New Orleans Saints"))
        assertEquals(play("new orleans saints"), VoiceCommands.parse("Pon los New Orleans Saints"))
        assertEquals(play("telemundo"), VoiceCommands.parse("¡Ponme Telemundo, por favor!"))
        assertEquals(play("espn"), VoiceCommands.parse("ESPN"))
    }

    @Test
    fun recordAndGrabaOnlyRecord() {
        assertEquals(record("new orleans saints"), VoiceCommands.parse("record New Orleans Saints"))
        assertEquals(record("miami dolphins"), VoiceCommands.parse("Record the Miami Dolphins"))
        assertEquals(record("miami dolphins"), VoiceCommands.parse("graba los Miami Dolphins"))
        assertEquals(record("jesse watters"), VoiceCommands.parse("Grábame Jesse Watters"))
        assertEquals(VoiceCommand(VoiceVerb.RECORD, "this", isThis = true), VoiceCommands.parse("record this"))
        assertEquals(VoiceCommand(VoiceVerb.RECORD, "esto", isThis = true), VoiceCommands.parse("graba esto"))
        // "Play my recording" is putting something on, not recording.
        assertEquals(VoiceVerb.PLAY, VoiceCommands.parse("play my recording of the Saints game")?.verb)
    }

    @Test
    fun aGameIsTheTeamWithTheGameWordTakenOff() {
        assertEquals(VoiceCommand(VoiceVerb.RECORD, "saints", isGame = true), VoiceCommands.parse("record the Saints game"))
        assertEquals(VoiceCommand(VoiceVerb.PLAY, "saints", isGame = true), VoiceCommands.parse("pon el juego de los Saints"))
        assertEquals(VoiceCommand(VoiceVerb.PLAY, "yankees", isGame = true), VoiceCommands.parse("Put on the Yankees game in Spanish"))
    }

    @Test
    fun sequelsKeepTheirNumberSaidAsAWordOrADigit() {
        assertEquals(play("home alone 2"), VoiceCommands.parse("play Home Alone 2"))
        assertEquals(play("home alone 2"), VoiceCommands.parse("pon Home Alone two"))
        assertEquals(play("shrek 2"), VoiceCommands.parse("pon Shrek dos"))
        assertEquals(play("shrek"), VoiceCommands.parse("pon Shrek"))
        assertEquals(play("toy story 3"), VoiceCommands.parse("play Toy Story part three"))
        // "One" stays a word ("Rogue One").
        assertEquals(play("rogue one"), VoiceCommands.parse("play Rogue One"))
    }

    @Test
    fun aChannelByItsNumber() {
        assertEquals(VoiceCommand(VoiceVerb.PLAY, "206", channelNumber = "206"), VoiceCommands.parse("go to channel 206"))
        assertEquals(VoiceCommand(VoiceVerb.PLAY, "206", channelNumber = "206"), VoiceCommands.parse("pon el canal 206"))
    }

    @Test
    fun nothingSaidIsNothing() {
        assertNull(VoiceCommands.parse(""))
        assertNull(VoiceCommands.parse("play"))
        assertNull(VoiceCommands.parse("pon el"))
    }

    private fun channel(name: String, number: String? = null) = LiveTvChannel(id = name, name = name, streamUrl = "", number = number)

    @Test
    fun channelsOnlyBySureNames() {
        val channels = listOf(channel("US: Fox News HD"), channel("Fox Sports 1"), channel("NBA TV"), channel("ESPN"), channel("ESPN 2"), channel("Telemundo", "206"))
        assertEquals("US: Fox News HD", VoiceChannels.find("fox news", channels)?.name)
        assertEquals("NBA TV", VoiceChannels.find("nba tv", channels)?.name)
        assertEquals("ESPN", VoiceChannels.find("espn", channels)?.name)
        assertEquals("ESPN 2", VoiceChannels.find("espn 2", channels)?.name)
        // A word inside a channel's name isn't that channel.
        assertNull(VoiceChannels.find("news", channels))
        assertNull(VoiceChannels.find("saints", channels))
        assertEquals("Telemundo", VoiceChannels.byNumber("206", channels)?.name)
        assertNull(VoiceChannels.byNumber("207", channels))
    }

    private fun team(name: String, id: String, league: String, short: String? = null) =
        SportsTeam(id = id, name = name, shortName = short, leagueId = league)

    @Test
    fun teamsByNameOrNicknameNeverACityAlone() {
        val teams = listOf(
            team("New Orleans Saints", "18", "football:nfl", "NO"),
            team("Miami Dolphins", "15", "football:nfl", "MIA"),
            team("New York Giants", "19", "football:nfl", "NYG"),
            team("New Orleans Pelicans", "3", "basketball:nba", "NO"),
            team("Boston Red Sox", "2", "baseball:mlb", "BOS"),
            team("San Francisco Giants", "26", "baseball:mlb", "SF"),
            team("Tigres del Licey", "667", "mlbstats:lidom")
        )
        assertEquals("New Orleans Saints", VoiceTeams.find("new orleans saints", teams)?.name)
        assertEquals("New Orleans Saints", VoiceTeams.find("saints", teams)?.name)
        assertEquals("Miami Dolphins", VoiceTeams.find("dolphins", teams)?.name)
        assertEquals("Miami Dolphins", VoiceTeams.find("delfines", teams)?.name)
        assertEquals("Boston Red Sox", VoiceTeams.find("medias rojas", teams)?.name)
        assertEquals("Boston Red Sox", VoiceTeams.find("red sox", teams)?.name)
        assertEquals("Tigres del Licey", VoiceTeams.find("licey", teams)?.name)
        // The bigger league first when two teams share a nickname; both are offered.
        assertEquals(listOf("New York Giants", "San Francisco Giants"), VoiceTeams.ranked("giants", teams).map { it.name })
        assertNull(VoiceTeams.find("new orleans", teams))
        assertNull(VoiceTeams.find("home alone", teams))
    }

    private fun title(name: String, votes: Int, original: String? = null) = VoiceTitles.Candidate(name, original, votes)

    @Test
    fun titlesTheOneSaidAndItsNumber() {
        val homeAlone = listOf(title("Home Alone", 11000), title("Home Alone 2: Lost in New York", 8000), title("Home Sweet Home Alone", 600))
        assertEquals(0, VoiceTitles.best("home alone", homeAlone))
        assertEquals(1, VoiceTitles.best("home alone 2", homeAlone))
        val shrek = listOf(title("Shrek 2", 12000), title("Shrek", 17000), title("Shrek the Third", 9000), title("Shrek the Halls", 400))
        assertEquals(1, VoiceTitles.best("shrek", shrek))
        assertEquals(0, VoiceTitles.best("shrek 2", shrek))
        val rocky = listOf(title("Rocky", 9000), title("Rocky II", 4000))
        assertEquals(1, VoiceTitles.best("rocky 2", rocky))
        // "Mi pobre angelito": its Spanish name as the title (the original in English).
        assertEquals(0, VoiceTitles.best("mi pobre angelito", listOf(title("Mi pobre angelito", 11000, "Home Alone"))))
        assertNull(VoiceTitles.best("john wick", listOf(title("Johnny English", 3000))))
    }

    @Test
    fun aShowOnNowByTheStartOfItsName() {
        assertTrue(VoiceShows.matches("jesse watters", "Jesse Watters Primetime"))
        assertTrue(VoiceShows.matches("the five", "The Five"))
        assertFalse(VoiceShows.matches("five", "Fox News Live"))
        assertFalse(VoiceShows.matches("jes", "Jesse Watters Primetime"))
    }
}
