package de.spahr.ausgaben.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface KmyPendingDeleteDao {

    @Insert
    void insert(KmyPendingDelete d);

    @Query("SELECT * FROM kmy_pending_delete")
    List<KmyPendingDelete> getAll();

    @Query("DELETE FROM kmy_pending_delete WHERE id IN (:ids)")
    void deleteByIds(List<Long> ids);

    /**
     * Verwirft die Vormerkungen, die auf eine Buchung mit diesem Konto, Betrag und Tag zielen.
     * Gebraucht, wenn die Transaktion gesperrt ist – in KMyMoney abgeglichen oder eine Mischbuchung –
     * und deshalb nie mehr gelöscht wird. Der Empfänger zählt hier bewusst nicht: Eine vor der Sperre
     * eingelesene Buchung kann einen anderen getragen haben (die Geisterzeile eines Kontos ohne Betrag
     * hieß „Girokonto", neu eingelesen hat sie keinen). Trifft das zufällig eine fremde Vormerkung, wird
     * deren Löschung nicht übertragen und die Buchung kommt beim Import wieder – die sichere Richtung.
     */
    @Query("DELETE FROM kmy_pending_delete WHERE account = :account COLLATE NOCASE "
            + "AND signed_cents = :signedCents AND created_at >= :dayStart AND created_at < :dayEnd")
    void deleteByAccountAmountDay(String account, long signedCents, long dayStart, long dayEnd);

    /** Alle Vormerkungen verwerfen – beim Wechsel weg vom .kmy-Schreibziel. */
    @Query("DELETE FROM kmy_pending_delete")
    void deleteAll();
}
