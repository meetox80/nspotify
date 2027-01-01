package me.kotwicha.nspotify.bridge

import me.kotwicha.nspotify.model.DeviceKind
import me.kotwicha.nspotify.model.FieldType
import me.kotwicha.nspotify.model.ItemType
import me.kotwicha.nspotify.model.Repeat
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsingTest {
    private fun json(text: String) = JSONObject(text)

    @Test
    fun itemReadsEveryField() {
        val item = parseItem(
            json(
                """{"type":"track","uri":"spotify:track:1","uid":"u","title":"Song","subtitle":"Band","image":"https://i/1",
                "duration":215000,"albumUri":"spotify:album:9","artists":[{"uri":"spotify:artist:2","name":"Band"}],
                "liked":true,"mix":false,"pinned":true,"added":true,"owned":true,"plays":12345,"explicit":true}""",
            ),
        )
        assertEquals(ItemType.Track, item.type)
        assertEquals("spotify:track:1", item.uri)
        assertEquals("u", item.uid)
        assertEquals("Song", item.title)
        assertEquals("Band", item.subtitle)
        assertEquals("https://i/1", item.image)
        assertEquals(215000L, item.duration)
        assertEquals("spotify:album:9", item.albumUri)
        assertEquals(listOf("spotify:artist:2" to "Band"), item.artists.map { it.uri to it.name })
        assertTrue(item.liked)
        assertFalse(item.mix)
        assertTrue(item.pinned)
        assertTrue(item.added)
        assertTrue(item.owned)
        assertEquals(12345L, item.plays)
        assertTrue(item.explicit)
    }

    @Test
    fun itemDefaultsWhenFieldsAreMissing() {
        val item = parseItem(json("""{"uri":"spotify:track:1","image":null,"uid":""}"""))
        assertEquals(ItemType.Other, item.type)
        assertNull(item.uid)
        assertNull(item.image)
        assertNull(item.albumUri)
        assertEquals("", item.title)
        assertEquals(0L, item.duration)
        assertTrue(item.artists.isEmpty())
        assertFalse(item.liked)
    }

    @Test
    fun itemTypeMapsEveryWireName() {
        for (type in ItemType.entries.filter { it != ItemType.Other }) {
            assertEquals(type, ItemType.of(type.wire))
        }
        assertEquals(ItemType.Other, ItemType.of("podcast"))
        assertEquals(ItemType.Other, ItemType.of(""))
    }

    @Test
    fun itemsSkipEntriesThatAreNotObjects() {
        val items = parseItems(JSONArray("""[{"uri":"a"},null,"x",{"uri":"b"}]"""))
        assertEquals(listOf("a", "b"), items.map { it.uri })
    }

    @Test
    fun itemsFromNothingAreEmpty() {
        assertTrue(parseItems(null).isEmpty())
    }

    @Test
    fun sectionsKeepTheirItems() {
        val sections = parseSections(
            JSONArray("""[{"title":"Recent","items":[{"uri":"a"},{"uri":"b"}]},{"title":"Empty"}]"""),
        )
        assertEquals(listOf("Recent", "Empty"), sections.map { it.title })
        assertEquals(listOf("a", "b"), sections[0].items.map { it.uri })
        assertTrue(sections[1].items.isEmpty())
    }

    @Test
    fun playerReadsTransportAndDevices() {
        val player = parsePlayer(
            json(
                """{"track":{"uri":"spotify:track:1"},"playing":true,"position":4000,"duration":90000,"shuffle":true,
                "repeat":"context","context":"spotify:album:1","queue":[{"uri":"spotify:track:2"}],"device":"d1",
                "local":false,"devices":[{"id":"d1","name":"Laptop","kind":"computer","active":true,"here":true,
                "volume":0.5,"adjustable":true},{"id":"d2","name":"Box","kind":"gramophone","volume":1}]}""",
            ),
            receivedAt = 77L,
        )
        assertEquals("spotify:track:1", player.track?.uri)
        assertTrue(player.playing)
        assertEquals(4000L, player.position)
        assertEquals(90000L, player.duration)
        assertTrue(player.shuffle)
        assertEquals(Repeat.Context, player.repeat)
        assertEquals("spotify:album:1", player.context)
        assertEquals(listOf("spotify:track:2"), player.queue.map { it.uri })
        assertEquals("d1", player.device)
        assertFalse(player.local)
        assertEquals(77L, player.receivedAt)
        assertEquals(listOf(DeviceKind.Computer, DeviceKind.Other), player.devices.map { it.kind })
        assertEquals(0.5f, player.devices[0].volume, 0f)
        assertTrue(player.devices[0].here)
        assertFalse(player.devices[1].active)
    }

    @Test
    fun playerDefaultsToLocalPlaybackWithoutARepeatMode() {
        val player = parsePlayer(json("{}"), receivedAt = 0L)
        assertNull(player.track)
        assertTrue(player.local)
        assertEquals(Repeat.Off, player.repeat)
        assertTrue(player.queue.isEmpty())
        assertTrue(player.devices.isEmpty())
    }

    @Test
    fun repeatCyclesThroughEveryMode() {
        assertEquals(Repeat.Context, Repeat.Off.next())
        assertEquals(Repeat.Track, Repeat.Context.next())
        assertEquals(Repeat.Off, Repeat.Track.next())
        assertEquals(Repeat.Off, Repeat.of("nonsense"))
    }

    @Test
    fun nowReadsTheBackgroundSnapshot() {
        val now = parseNow(
            json("""{"uri":"spotify:track:1","playing":true,"position":1500,"duration":60000}"""),
            receivedAt = 5L,
        )
        assertEquals("spotify:track:1", now.uri)
        assertTrue(now.playing)
        assertEquals(1500L, now.position)
        assertEquals(60000L, now.duration)
        assertEquals(5L, now.receivedAt)
    }

    @Test
    fun nowWithoutATrackHasNoUri() {
        assertNull(parseNow(json("""{"uri":null,"playing":false,"position":0,"duration":0}"""), 0L).uri)
    }

    @Test
    fun formReadsFieldsAndButtons() {
        val form = parseForm(
            json(
                """{"title":"Log in","text":["a","b"],"errors":["bad"],"fields":[
                {"id":"user","type":"text","label":"Email"},
                {"id":"pin","type":"code","length":6},
                {"id":"tos","type":"checkbox","checked":true},
                {"id":"phone","type":"tel"},{"id":"odd","type":"color"}],
                "buttons":[{"id":"go","label":"Continue","primary":true},{"id":"skip","label":"Skip","minor":true}],
                "captcha":true}""",
            ),
        )
        assertEquals("Log in", form.title)
        assertEquals(listOf("a", "b"), form.text)
        assertEquals(listOf("bad"), form.errors)
        assertEquals(
            listOf(FieldType.Text, FieldType.Code, FieldType.Checkbox, FieldType.Phone, FieldType.Text),
            form.fields.map { it.type },
        )
        assertEquals(6, form.fields[1].length)
        assertTrue(form.fields[2].checked)
        assertEquals(listOf(true, false), form.actions.map { it.primary })
        assertEquals(listOf(false, true), form.actions.map { it.minor })
        assertTrue(form.captcha)
    }

    @Test
    fun textTreatsNullAndEmptyAsMissing() {
        val source = json("""{"a":null,"b":"","c":"x"}""")
        assertNull(source.text("a"))
        assertNull(source.text("b"))
        assertNull(source.text("absent"))
        assertEquals("x", source.text("c"))
    }

    @Test
    fun stringsKeepEveryEntry() {
        assertEquals(listOf("a", "b"), JSONArray("""["a","b"]""").strings())
        assertTrue((null as JSONArray?).strings().isEmpty())
    }
}
