package eg.rafeeq.trains

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TrainCrowdLogicTest {
    private val now=Instant.parse("2026-12-25T12:00:00Z")
    private val from=EnrStation("الجيزة","Giza","606535390282645575","1",true,30.01,31.20)
    private val to=EnrStation("سوهاج","Sohag","606535391364776008","2",true,26.55,31.69)
    private val mid=EnrStation("أسيوط","Asyut","606535391364775989","3",true,27.18,31.18)
    private val train=Train("2000",null,from,to,LocalDate.of(2026,12,25),
        "2026-12-25T10:00:00+02:00","2026-12-25T17:00:00+02:00",
        420,emptyList(),0,false,source=SourceAttribution("fixture",null,now))
    private val stop=TrainStop(mid.id,mid,1,null,null,1000,2)
    private fun pos(at:Instant=now, station:TrainStop=stop, distance:Int?=10, kind:LivePosition.Kind=LivePosition.Kind.GPS)=
        LivePosition(kind,train.number,train.date,station,distance,null,null,at)
    private val origin=TrainStop(from.id,from,0,null,null,0,2)
    private fun fix(at:Instant,accuracy:Float=20f,station:EnrStation=mid)=GpsFix(station.latitude!!,station.longitude!!,at,accuracy)

    @Test fun explicitRideIdentityAndWindow(){
        val r=CrowdRide.from(train)!!
        assertEquals(from.id,r.fromId)
        assertEquals(to.id,r.toId)
        assertTrue(r.activeAt(now))
        assertFalse(r.activeAt(now.minusSeconds(8*3600)))
        assertFalse(r.activeAt(now.plusSeconds(30*3600)))
        assertNull(CrowdRide.from(train.copy(departIso="not a date")))
    }

    @Test fun departedPrivateTrackingEntryIsNotACrowdPilotFeature(){
        val ride=CrowdRide.from(train)!!
        val dep=Instant.ofEpochMilli(ride.departMs)
        assertFalse(ride.eligibleForDepartedEntry(dep.minusSeconds(1)))
        assertTrue(ride.eligibleForDepartedEntry(dep))
        assertTrue(ride.eligibleForDepartedEntry(now))
        assertTrue(ride.eligibleForDepartedEntry(dep.plusSeconds(24*3600L)))
        assertFalse(ride.eligibleForDepartedEntry(dep.plusSeconds(24*3600L+1)))
        assertFalse(ride.copy(fromId=ride.toId).eligibleForDepartedEntry(now))
    }

    @Test fun twoIndependentFreshFixesRequiredAndNoDuplicateStation(){
        val gate=CrowdStationGate()
        assertNull(gate.accept(pos(station=origin),fix(now,station=from),now))
        val first=now.plusSeconds(20)
        assertNull(gate.accept(pos(first,origin),fix(first,station=from),first))
        assertFalse(gate.routeConfirmed)
        val later=now.plusSeconds(3*3600)
        assertNull(gate.accept(pos(later),fix(later),later))
        val confirmed=later.plusSeconds(20)
        val signal=gate.accept(pos(confirmed),fix(confirmed),confirmed)!!
        assertEquals(mid.id,signal.stationId)
        assertEquals(from.id,signal.previousStationId)
        assertEquals(first.toEpochMilli()/60_000,signal.previousObservedMinute)
        assertEquals(confirmed.toEpochMilli()/60_000,signal.observedMinute)
        assertTrue(gate.routeConfirmed)
        assertNull(gate.accept(pos(confirmed.plusSeconds(70)),fix(confirmed.plusSeconds(70)),confirmed.plusSeconds(70)))
    }

    @Test fun staleInvalidEstimateAndImpreciseCannotReport(){
        val gate=CrowdStationGate()
        assertNull(gate.accept(pos(kind=LivePosition.Kind.SCHEDULE_ESTIMATE),fix(now),now))
        val late=now.plusSeconds(20)
        assertNull(gate.accept(pos(late),fix(late,500f),late))
        val later=late.plusSeconds(20)
        assertNull(gate.accept(pos(later,distance=280),fix(later,30f),later))
        val oldFix=later.plusSeconds(10)
        assertNull(gate.accept(pos(oldFix),fix(oldFix),oldFix.plusSeconds(100)))
    }

    @Test fun noTeleportAndLateRideAndConsentScope(){
        val gate=CrowdStationGate()
        assertNull(gate.accept(pos(station=origin),fix(now,station=from),now))
        val first=now.plusSeconds(20)
        assertNull(gate.accept(pos(first,origin),fix(first,station=from),first))
        val jump=now.plusSeconds(60)
        assertNull(gate.accept(pos(jump),fix(jump),jump))
        val jump2=jump.plusSeconds(20)
        assertNull(gate.accept(pos(jump2),fix(jump2),jump2))
        assertFalse(gate.routeConfirmed)
        val late=now.plusSeconds(12*3600)
        assertNull(gate.accept(pos(late),fix(late),late))
        val late2=late.plusSeconds(20)
        assertNotNull(gate.accept(pos(late2),fix(late2),late2))
        val ride=CrowdRide.from(train)!!
        assertTrue(ride.activeAt(late))
        val grant=CrowdConsentGrant(ride,"account-fixture")
        assertTrue(grant.permits(ride,"account-fixture"))
        assertFalse(grant.permits(ride,"another-fixture"))
        assertFalse(grant.permits(ride,null))
        assertFalse(grant.permits(ride.copy(number="2001"),"account-fixture"))
    }
}
