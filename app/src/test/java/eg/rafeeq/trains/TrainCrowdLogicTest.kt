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
    private fun fix(at:Instant,accuracy:Float=20f)=GpsFix(mid.latitude!!,mid.longitude!!,at,accuracy)

    @Test fun explicitRideIdentityAndWindow(){
        val r=CrowdRide.from(train)!!
        assertEquals(from.id,r.fromId)
        assertEquals(to.id,r.toId)
        assertTrue(r.activeAt(now))
        assertFalse(r.activeAt(now.minusSeconds(8*3600)))
        assertFalse(r.activeAt(now.plusSeconds(30*3600)))
        assertNull(CrowdRide.from(train.copy(departIso="not a date")))
    }

    @Test fun twoIndependentFreshFixesRequiredAndNoDuplicateStation(){
        val gate=CrowdStationGate()
        assertNull(gate.accept(pos(),fix(now),now))
        assertNull(gate.accept(pos(),fix(now),now))
        val later=now.plusSeconds(20)
        val signal=gate.accept(pos(later),fix(later),later)!!
        assertEquals(mid.id,signal.stationId)
        assertEquals(later.toEpochMilli()/60_000,signal.observedMinute)
        assertNull(gate.accept(pos(later.plusSeconds(70)),fix(later.plusSeconds(70)),later.plusSeconds(70)))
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
}
