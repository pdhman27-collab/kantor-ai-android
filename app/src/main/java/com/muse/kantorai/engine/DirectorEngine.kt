package com.muse.kantorai.engine

/** Jenis perintah pemilik setelah diklasifikasi Director (Ara). */
enum class CommandType {
    KAMPANYE,
    PUBLIKASI,
    SAPAAN,
    UMUM
}

/**
 * Mesin Director lokal — tanpa LLM. Semua hasil kerja adalah template +
 * logika lokal di perangkat, dan setiap draf diberi label "Draf lokal"
 * supaya jujur. Draf yang sudah dibuat disinkron ke Firestore supaya
 * perangkat lain di kantor yang sama bisa melihatnya.
 */
object DirectorEngine {

    private val employeeNames = listOf("Ara", "Bimo", "Citra", "Damar", "Elara", "Faris", "Galih", "Muse")

    fun classify(text: String): CommandType {
        val t = text.lowercase()
        return when {
            t.contains("posting sekarang") || t.contains("posting") ||
                t.contains("publish") || t.contains("terbitkan") -> CommandType.PUBLIKASI
            t.contains("kampanye") || t.contains("riset") || t.contains("artikel") ||
                t.contains("caption") || t.contains("buatkan") || t.contains("buat") -> CommandType.KAMPANYE
            t.contains("halo") || t.contains("hai") || t.contains("pagi") ||
                t.contains("siang") || t.contains("sore") || t.contains("malam") ||
                t.contains("apa kabar") || t.contains("terima kasih") ||
                t.contains("makasih") -> CommandType.SAPAAN
            else -> CommandType.UMUM
        }
    }

    /** Ambil nama produk dari perintah dengan membuang kata perintah. */
    fun extractProduct(text: String): String {
        var cleaned = text.trim()
        val stopwords = listOf(
            "buatkan", "buat", "kampanye", "tolong", "untuk", "tentang",
            "sebuah", "saya", "mau", "dong", "riset", "artikel", "caption"
        )
        for (word in stopwords) {
            cleaned = cleaned.replace(Regex("(?i)\\b$word\\b"), " ")
        }
        cleaned = cleaned.replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) return "produk"
        return cleaned.split(" ").take(5).joinToString(" ")
    }

    /** Nama karyawan yang di-mention dengan @Nama di pesan. */
    fun mentionedEmployees(text: String): List<String> {
        return employeeNames.filter { text.contains("@$it") }
    }

    fun researchDraft(product: String): String = """
        Riset produk: $product

        • Target pasar: pengguna yang mencari perawatan praktis sehari-hari.
        • Keunggulan: mudah dijelaskan dalam satu kalimat, cocok untuk konten singkat.
        • Angle konten: sebelum–sesudah, cara pakai, dan testimoni singkat.
        • Kompetitor: banyak produk sejenis — bedakan lewat cerita dan bukti pemakaian.

        — Draf lokal, dibuat di perangkat.
    """.trimIndent()

    fun articleDraft(product: String): String = """
        $product: Kenapa Layak Dicoba

        $product hadir untuk rutinitas harian yang simpel. Manfaat utamanya mudah dirasakan: praktis dipakai, hasilnya terlihat dalam pemakaian rutin, dan harganya masuk akal untuk kebanyakan orang.

        Cara pakainya pun tidak ribet — cukup ikuti langkah dasarnya setiap hari. Untuk hasil terbaik, gunakan secara konsisten dan perhatikan respons serta kebutuhan masing-masing.

        Kesimpulan: kalau kamu mencari produk harian yang praktis dan terjangkau, $product patut masuk daftar coba.

        — Draf lokal, dibuat di perangkat.
    """.trimIndent()

    fun captionDraft(product: String): String = """
        $product — simpel, praktis, dan layak dicoba!

        Rutinitas harian jadi lebih gampang. Sudah coba? Ceritakan pengalamanmu di kolom komentar.

        #KantorAI #${product.replace(" ", "")} #PerawatanHarian

        — Draf lokal, dibuat di perangkat.
    """.trimIndent()

    fun directReply(text: String): String {
        val t = text.lowercase()
        return when {
            t.contains("terima kasih") || t.contains("makasih") ->
                "Sama-sama! Senang bisa membantu. Ada lagi yang bisa saya kerjakan?"
            t.contains("apa kabar") ->
                "Kabar baik! Semua karyawan siap bekerja. Mau saya buatkan kampanye, riset, atau artikel?"
            t.contains("halo") || t.contains("hai") || t.contains("pagi") ||
                t.contains("siang") || t.contains("sore") || t.contains("malam") ->
                "Halo! Saya Muse, asisten pribadi kamu di Kantor Muse. Saya bisa bantu buatkan kampanye (riset → artikel → caption), atau jawab pertanyaan. Coba ketik: \"Buatkan kampanye serum niacinamide\"."
            else ->
                "Siap. Saya bisa bantu: buatkan kampanye (riset → artikel → caption), buatkan artikel, atau buatkan caption. Ketik \"posting sekarang\" kalau mau mempublikasikan — saya minta persetujuan kamu dulu."
        }
    }
}
