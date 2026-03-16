package upmc.akka.ppc

import akka.actor._

object ProviderActor {
  // Message sent by Conductor to Provider with the dice roll result (sum 2–12)
  case class GetMeasure(diceSum: Int)
}

/**
 * ProviderActor keeps track of the current position within a menuet (0–15).
 * Positions 0–7 use measures1 (table 1, part 1) and positions 8–15 use measures2
 * (table 2, part 2).  For a dice sum `d` and column `col`:
 *   measureIndex = part * 88 + (d - 2) * 8 + col
 * This uniquely maps each (position, diceSum) pair to one of the 176 measures.
 */
class ProviderActor(database: ActorRef) extends Actor {
  import DataBaseActor.Measure

  // Tracks which of the 16 measure slots in the current menuet we are filling
  var position: Int = 0

  // Holds the Conductor's ActorRef so we can forward the measure back
  var conductorRef: ActorRef = context.system.deadLetters

  def receive = {

    case ProviderActor.GetMeasure(diceSum) =>
      val col          = position % 8
      val row          = diceSum - 2          // 0–10
      val part         = position / 8         // 0 → table 1, 1 → table 2
      val measureIndex = part * 88 + row * 8 + col  // 0–175
      position = (position + 1) % 16
      conductorRef = sender()
      database ! DataBaseActor.GetMeasure(measureIndex)

    case m: Measure =>
      conductorRef ! m
  }
}
