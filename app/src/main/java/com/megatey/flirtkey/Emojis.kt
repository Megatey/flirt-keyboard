package com.megatey.flirtkey

/** Emoji sets for the emoji panel. Kept to emojis that show on Android 8 and newer. */
object Emojis {

    data class Category(val icon: String, val emojis: List<String>)

    private fun list(s: String) = s.trim().split(Regex("\\s+"))

    val CATEGORIES = listOf(
        Category("😀", list("""
            😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🤩
            🥳 😏 😒 😞 😔 😟 😕 🙁 ☹️ 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗
            🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈
            👿 👹 👺 🤡 💩 👻 💀 👽 🤖 🎃 😺 😸 😹 😻 😼 😽 🙀 😿 😾 🙈 🙉 🙊
        """)),
        Category("❤️", list("""
            ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 💌 💋 😘 😍 🥰 😻 💑 💏 👩‍❤️‍👨
            👨‍❤️‍👨 👩‍❤️‍👩 🌹 🥀 🌷 💐 🌸 🍫 🍷 🥂 🍾 💍 💎 🎁 🔥 ✨ 💫 ⭐ 🌟 🦋
        """)),
        Category("👋", list("""
            👋 🤚 🖐️ ✋ 🖖 👌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 🖕 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏
            ✍️ 💅 🤳 💪 🦵 🦶 👂 👃 🧠 👀 👁️ 👅 👄 👶 🧒 👦 👧 🧑 👨 👩 🧔 👱 👴 👵 🙍 🙎 🙅 🙆 💁 🙋
            🙇 🤦 🤷 💃 🕺 👯 🧖 🛀 🛌 👫 👭 👬 👪 🗣️ 👤 👥
        """)),
        Category("🐶", list("""
            🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🐛 🦋
            🐌 🐞 🐜 🦗 🕷️ 🦂 🐢 🐍 🦎 🐙 🦑 🦐 🦀 🐡 🐠 🐟 🐬 🐳 🐋 🦈 🐊 🐅 🐆 🦓 🦍 🐘 🦛 🦏 🐪 🦒
            🦘 🐃 🐂 🐄 🐎 🐖 🐏 🐑 🐐 🦌 🐕 🐩 🐈 🐓 🦃 🦚 🦜 🦢 🕊️ 🐇 🦝 🦔 🌵 🎄 🌲 🌳 🌴 🌱 🌿 ☘️
            🍀 🍁 🍂 🍃 🌺 🌻 🌼 🌞 🌝 🌚 🌙 🌎 🪐 ⭐ ⚡ 🌈 ☀️ ⛅ ☁️ 🌧️ ⛈️ ❄️ ☃️ 🌊 💧
        """)),
        Category("🍔", list("""
            🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥬 🥒 🌶️ 🌽 🥕 🧄 🧅 🥔 🍠 🥐
            🍞 🥖 🧀 🥚 🍳 🥞 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍙 🍚 🍘 🍥
            🍦 🍧 🍨 🍩 🍪 🎂 🍰 🧁 🥧 🍫 🍬 🍭 🍮 🍯 🍼 🥛 ☕ 🍵 🧃 🥤 🍶 🍺 🍻 🥂 🍷 🥃 🍸 🍹 🍾 🧊
        """)),
        Category("⚽", list("""
            ⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🏸 🥅 🏒 🏏 ⛳ 🏹 🎣 🥊 🥋 ⛸️ 🎿 🏂 🏋️ 🤸 🤾 🏌️ 🏄 🏊 🚴 🏆 🥇
            🥈 🥉 🏅 🎖️ 🎫 🎟️ 🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 🎲 🎯 🎳 🎮 🎰 🧩 🚗 🚕 🚌 🏍️ ✈️ 🚀
            🛳️ 🏠 🏡 🏢 🏥 🏦 🏨 🏪 🏫 ⛪ 🕌 🏖️ 🏝️ ⛰️ 🗽 🎡 🎢 🎠 🎉 🎊 🎈 🎀 🎁
        """)),
        Category("💡", list("""
            ⌚ 📱 💻 ⌨️ 🖥️ 🖨️ 📷 📸 📹 🎥 📞 ☎️ 📺 📻 ⏰ ⌛ ⏳ 💡 🔦 🕯️ 💸 💵 💴 💶 💷 💰 💳 💎 ⚖️ 🔧
            🔨 🔩 ⚙️ 🔫 💣 🔪 🛡️ 🚬 💊 💉 🌡️ 🧹 🧺 🧻 🚽 🚿 🛁 🔑 🗝️ 🚪 🛋️ 🛏️ 🧸 🛍️ 🛒 🎁 ✉️ 📩 📦 📝
            📅 📌 📎 ✂️ 📚 📖 🔖 🔗 🔒 🔓 👓 🕶️ 👔 👕 👖 👗 👙 👚 👛 👜 👠 👡 👢 👞 👟 🧢 👒 🎓 👑 💄
        """)),
        Category("🔣", list("""
            ✅ ☑️ ✔️ ❌ ❎ ➕ ➖ ➗ ✖️ ♾️ ‼️ ⁉️ ❓ ❔ ❕ ❗ 〰️ 💯 🔞 📵 🚫 ⛔ ⭕ 🛑 💢 ♨️ 💤 🔔 🔕 🎵
            🎶 💬 💭 🗯️ ♠️ ♣️ ♥️ ♦️ 🃏 🀄 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🟤 🔺 🔻 🔸 🔹 🔶 🔷 ▶️ ⏸️ ⏹️ ⏺️ ⏭️
            ⏮️ 🔀 🔁 🔂 ◀️ 🔼 🔽 ➡️ ⬅️ ⬆️ ⬇️ ↗️ ↘️ ↙️ ↖️ ↕️ ↔️ 🔄 🆗 🆕 🆒 🆓 🆙 🆘 ™️ ©️ ®️ 🇳🇬 🏳️‍🌈 🏁
        """)),
    )

    /** Emoji suggested in the word bar for a word (like SwiftKey's emoji predictions). */
    private val PREDICT: Map<String, String> = run {
        val m = HashMap<String, String>()
        fun add(e: String, words: String) = words.split(' ').forEach { m[it] = e }
        add("❤️", "love loving loved heart babe bae darling")
        add("😍", "beautiful gorgeous crush stunning")
        add("🥰", "cute adorable sweetheart")
        add("😘", "kiss kisses mwah")
        add("😂", "lol lmao haha hahaha funny laugh laughing")
        add("😊", "happy glad smile smiling")
        add("😢", "sad cry crying tears")
        add("😭", "sobbing heartbroken")
        add("😔", "sorry regret")
        add("🥺", "miss missing please")
        add("😠", "angry mad annoyed vex")
        add("😎", "cool chill")
        add("🎉", "party congrats congratulations celebrate")
        add("🎂", "birthday cake")
        add("🍔", "food burger")
        add("😋", "hungry yummy delicious")
        add("😴", "sleep sleepy tired")
        add("🌙", "night goodnight")
        add("☀️", "morning sunny sun")
        add("☕", "coffee tea")
        add("🍺", "beer drinks")
        add("💰", "money cash pay paid")
        add("🎵", "music song songs")
        add("📱", "phone call")
        add("👶", "baby")
        add("🐶", "dog puppy")
        add("🐱", "cat kitten")
        add("🌧️", "rain raining")
        add("🚗", "car drive driving")
        add("🏠", "home house")
        add("💼", "work office job")
        add("💪", "gym strong workout")
        add("😮", "wow")
        add("😱", "omg shocked")
        add("🤔", "think thinking hmm")
        add("💡", "idea")
        add("🤗", "hug hugs")
        add("🥵", "hot")
        add("🥶", "cold freezing")
        add("🤒", "sick ill")
        add("🙏", "thanks thank amen abeg pray")
        add("👍", "ok okay yes sure alright")
        add("👋", "hi hello hey bye")
        add("🔥", "fire lit")
        add("🌹", "rose roses flower flowers")
        add("⭐", "star")
        add("🏆", "win won winner")
        add("⚽", "football soccer")
        add("🎮", "game gaming")
        add("😩", "wahala stress stressed")
        add("😳", "omo")
        add("🍕", "pizza")
        add("✈️", "travel flight trip")
        add("🎁", "gift present surprise")
        add("💯", "true facts")
        m
    }

    fun predict(word: String): String? = PREDICT[word.lowercase()]
}
