package kr.docuview.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * MIGRATION_1_2 검증: v1(문서+북마크) DB를 만들고 마이그레이션을 돌려
 * v2 구조와 일치하는지, page_annotations가 정상 동작하는지 확인한다.
 *
 * v1 스키마 JSON(1.json)은 2.json에서 page_annotations를 뺀 구조다. 실제 v1
 * 설치본의 identityHash 기록은 남아 있지 않으므로, 이 테스트의 목적은
 * "v1 구조 → MIGRATION_1_2 → v2 구조 일치"다(구버전 사용자 데이터 호환의
 * 회귀 방지). 구조가 달라지면 runMigrationsAndValidate가 즉시 실패한다.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        DocumentDatabase::class.java,
    )

    @Test
    fun migrate1To2_createsPageAnnotations() {
        val dbName = "migration-test-1to2"

        // v1 구조로 DB를 만들고 대표 데이터를 넣는다.
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                "INSERT INTO documents (id, displayName, extension, localPath, sizeBytes, lastOpenedAt, lastPage, totalPages) " +
                    "VALUES ('doc-1', '옛날문서.hwp', 'hwp', '/tmp/x.hwp', 1234, 1000, 3, 10)",
            )
            db.execSQL(
                "INSERT INTO bookmarks (documentId, pageIndex, createdAt) VALUES ('doc-1', 3, 1001)",
            )
        }

        // 마이그레이션을 돌리고 v2 스키마와 일치하는지 검증한다.
        val v2 = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)

        // 기존 데이터가 보존됐는지 확인.
        v2.query("SELECT id, displayName, lastPage FROM documents WHERE id = 'doc-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("doc-1", cursor.getString(0))
            assertEquals("옛날문서.hwp", cursor.getString(1))
            assertEquals(3, cursor.getInt(2))
        }
        v2.query("SELECT pageIndex FROM bookmarks WHERE documentId = 'doc-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(3, cursor.getInt(0))
        }

        // 새 테이블에 레코드를 넣고 읽을 수 있는지 확인.
        v2.execSQL(
            "INSERT INTO page_annotations (documentId, strokeId, pageIndex, tool, color, points, text, createdAt) " +
                "VALUES ('doc-1', 's1', 3, 'PEN', '#FF3B30', '[[0.1,0.2],[0.3,0.4]]', NULL, 2000)",
        )
        v2.query("SELECT tool, points FROM page_annotations WHERE documentId = 'doc-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("PEN", cursor.getString(0))
            assertEquals("[[0.1,0.2],[0.3,0.4]]", cursor.getString(1))
        }

        v2.close()
    }

    @Test
    fun migrate1To2_pageAnnotationsIndexExists() {
        val dbName = "migration-test-1to2-index"
        helper.createDatabase(dbName, 1).close()

        val v2 = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)
        // MIGRATION_1_2가 만든 인덱스가 실제로 존재하는지 확인.
        v2.query(
            "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_page_annotations_documentId_pageIndex'",
        ).use { cursor ->
            assertTrue("인덱스 index_page_annotations_documentId_pageIndex가 없다", cursor.moveToFirst())
        }
        v2.close()
    }
}
