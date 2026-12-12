package com.muse.kantorai.data

/**
 * Daftar karyawan internal bawaan Kantor Muse.
 * Semuanya kind = INTERNAL dan connection = SIAP_INTERNAL:
 * label UI mereka "Siap (internal)", bukan "Terhubung".
 */
object SeedData {
    val employees: List<Employee> = listOf(
        Employee("emp_ara", "Ara", "Director", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_bimo", "Bimo", "Manager", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_citra", "Citra", "Product Research", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_damar", "Damar", "Article & Blog", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_elara", "Elara", "Pinterest", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_faris", "Faris", "IG & FB Posting", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_galih", "Galih", "YouTube Video", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL),
        Employee("emp_muse", "Muse", "Asisten Pribadi Pemilik", EmployeeKind.INTERNAL, ConnectionStatus.SIAP_INTERNAL)
    )

    const val OWNER_ID = "pemilik"
    const val OWNER_NAME = "Pemilik"
}
