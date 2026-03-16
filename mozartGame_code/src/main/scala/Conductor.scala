package upmc.akka.ppc

import akka.actor._
import scala.concurrent.duration._
import scala.concurrent.ExecutionContext.Implicits.global

object ConductorActor {
  case class StartGame()
}

/**
 * ConductorActor orchestrates the Mozart dice game loop:
 *   1. On StartGame: throw two dice, ask Provider for the corresponding measure.
 *   2. On receiving a Measure: forward it to Player, then schedule a new
 *      StartGame in 1800 ms (one measure duration) to keep playing endlessly.
 */
class ConductorActor(provider: ActorRef, player: ActorRef) extends Actor {
  import ConductorActor._
  import DataBaseActor._

  val random = new scala.util.Random

  def receive = {

    case StartGame() =>
      val dice = random.nextInt(6) + 1 + random.nextInt(6) + 1  // 2–12
      println(s"Dice roll: $dice")
      provider ! ProviderActor.GetMeasure(dice)

    case m: Measure =>
      player ! m
      context.system.scheduler.scheduleOnce(1800 milliseconds, self, StartGame())
  }
}
