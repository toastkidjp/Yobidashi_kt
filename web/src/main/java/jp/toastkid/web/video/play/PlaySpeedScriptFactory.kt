package jp.toastkid.web.video.play

class PlaySpeedScriptFactory {

    fun make(rate: Double): String =
        """
        javascript:(function() {
            var players = videojs.getPlayers();
            var playerIds = Object.keys(players);
        
            if (playerIds.length > 0) {
                var player = players[playerIds[0]];
                player.playbackRate($rate);
                return 'ok: rate set to $rate';
            } else {
                return 'error: no videojs player found';
            }
        })()
        """

}