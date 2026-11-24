package com.uniflow.app.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifica el esquema exportado en `app/schemas/` y sirve de plantilla para las migraciones.
 *
 * Al añadir `Migration(N, N + 1)`: crear la base en la versión N con [helper], insertar datos
 * representativos, ejecutar `helper.runMigrationsAndValidate(NAME, N + 1, true, migración)` y
 * comprobar que los datos se conservan.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun esquemaV1Exportado_abreConRoomYConservaDatos() = runTest {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO student_profile (id, display_name, created_at, updated_at) " +
                    "VALUES ('perfil-1', 'Estudiante', 1000, 2000)",
            )
            close()
        }

        // Room valida el hash de identidad: falla si el JSON exportado no coincide con las entidades.
        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
            TEST_DB,
        ).addMigrations(*DatabaseMigrations.ALL).build()

        val profile = database.studentProfileDao().getProfile()
        assertEquals("perfil-1", profile?.id)
        assertEquals("Estudiante", profile?.displayName)
        assertEquals(1000L, profile?.createdAt)
        assertEquals(2000L, profile?.updatedAt)
        database.close()
    }

    @Test
    fun migracionesSonConsecutivasHastaLaVersionActual() {
        val migrations = DatabaseMigrations.ALL
        migrations.forEachIndexed { index, migration ->
            assertEquals("Cada migración avanza una versión", migration.startVersion + 1, migration.endVersion)
            if (index > 0) assertEquals(migrations[index - 1].endVersion, migration.startVersion)
        }
        val lastVersion = migrations.lastOrNull()?.endVersion ?: 1
        assertEquals("Las migraciones deben llegar a la versión actual", AppDatabase.VERSION, lastVersion)
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
