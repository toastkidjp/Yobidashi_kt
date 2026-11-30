package jp.toastkid.web.webview.attachment

class ContextMenuAttachment {

    operator fun invoke() = enableCopyJs

    companion object {

        private val enableCopyJs = """
            (function() {
                var style = document.createElement('style');
                style.innerHTML = '* { -webkit-user-select: text !important; user-select: text !important; -webkit-touch-callout: default !important; }';
                document.head.appendChild(style);
                
                document.onselectstart = null;
                document.oncopy = null;
                document.oncontextmenu = null;
                document.oncut = null;
                
                document.addEventListener('selectstart', function(e) { e.stopPropagation(); }, true);
                document.addEventListener('copy', function(e) { e.stopPropagation(); }, true);
                document.addEventListener('contextmenu', function(e) { e.stopPropagation(); }, true);
                
                document.querySelectorAll('*').forEach(function(el) {
                    el.style.webkitUserSelect = 'text';
                    el.style.userSelect = 'text';
                    el.style.webkitTouchCallout = 'default';
                });
            })();
        """.trimIndent()

    }
}