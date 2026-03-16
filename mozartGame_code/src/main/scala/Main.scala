package upmc.akka.ppc

import akka.actor.{Props, Actor, ActorRef, ActorSystem}

object Concert extends App {
  println("starting Mozart's game")

  val system = ActorSystem("MozartSystem")

  val database  = system.actorOf(Props[DataBaseActor],                           "database")
  val player    = system.actorOf(Props[PlayerActor],                             "player")
  val provider  = system.actorOf(Props(new ProviderActor(database)),             "provider")
  val conductor = system.actorOf(Props(new ConductorActor(provider, player)),    "conductor")

  conductor ! ConductorActor.StartGame()
}
