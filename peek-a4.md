# Peek A4
## MainActivity 690-940
690:             return@BackHandler
691:         }
692:         val now = System.currentTimeMillis()
693:         if (now - backStamp[0] in 1..EXIT_BACK_WINDOW_MS) {
694:             backStamp[0] = 0L
695:             // 0.84.0: لو التطبيق هو لانشر التلفزيون، الرجوع على الرئيسية مبيخرجوش منه.
696:             if (HomeLauncher.isDefaultHome) {
697:                 Toast.makeText(context, "Espi TV شاشتك الرئيسية — مفيش خروج بالرجوع", Toast.LENGTH_SHORT).show()
698:             } else {
699:                 (context as? Activity)?.finish()
700:             }
701:         } else {
702:             backStamp[0] = now
703:             Toast.makeText(context, EXIT_BACK_HINT, Toast.LENGTH_SHORT).show()
704:         }
705:     }
706: 
707:     Box(modifier = Modifier.fillMaxSize()) {
708:     AnimatedContent(
709:         targetState = screen,
710:         transitionSpec = {
711:             val duration = if (reducedMotion) 0 else SaqoulaMotion.l
712:             val enter = fadeIn(
713:                 animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
714:             ) + slideInHorizontally(
715:                 animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
716:                 initialOffsetX = { width -> width / 12 },
717:             )
718:             val exit = fadeOut(
719:                 animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
720:             ) + slideOutHorizontally(
721:                 animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
722:                 targetOffsetX = { width -> -width / 12 },
723:             )
724:             enter togetherWith exit
725:         },
726:         label = "screenTransition",
727:     ) { current ->
728:         screenStateHolder.SaveableStateProvider(screenStateKey(current)) {
729:         when (current) {
730:             is Screen.Home -> HomeScreen(
731:                 matches = matches,
732:                 onOpenRoute = openRoute,
733:                 onOpenMatch = openMatch,
734:                 onOpenNews = { screen = Screen.News },
735:                 onOpenWeather = { screen = Screen.Weather },
736:             )
737: 
738:             is Screen.Matches -> MatchesScreen(
739:                 matches = matches,
740:                 onOpenMatch = { match ->
741:                     matchReturn = Screen.Matches
742:                     screen = Screen.MatchDetails(matchKeyOf(match))
743:                 },
744:                 onOpenFixture = { fixture ->
745:                     fixtureReturn = Screen.Matches
746:                     screen = Screen.FixtureDetails(MatchAlerts.fixtureKey(fixture))
747:                 },
748:                 onBack = { screen = Screen.Home },
749:                 onOpenStandings = {
750:                     subReturn = Screen.Matches
751:                     screen = Screen.Standings
752:                 },
753:                 onOpenGoals = {
754:                     subReturn = Screen.Matches
755:                     screen = Screen.GoalsAssists
756:                 },
757:             )
758: 
759:             is Screen.MatchDetails -> {
760:                 val match = matches.firstOrNull { matchKeyOf(it) == current.matchKey }
761:                 if (match == null) {
762:                     LaunchedEffect(current.matchKey) { screen = Screen.Home }
763:                 } else {
764:                     MatchDetailsScreen(
765:                         match = match,
766:                         matches = matches,
767:                         onBack = { screen = matchReturn },
768:                         onOpenTeam = openTeam,
769:                     )
770:                 }
771:             }
772: 
773:             is Screen.FixtureDetails -> FixtureDetailsScreen(
774:                 fixtureKey = current.fixtureKey,
775:                 onBack = { screen = fixtureReturn },
776:                 onOpenChannels = { _ -> screen = Screen.MatchChannels(current.fixtureKey) },
777:             )
778: 
779:             is Screen.Standings -> StandingsScreen(
780:                 onOpenTeam = openTeam,
781:                 onBack = { screen = subReturn },
782:             )
783: 
784:             is Screen.TopScorers -> TopScorersScreen(
785:                 onBack = { screen = subReturn },
786:             )
787: 
788:             is Screen.GoalsAssists -> GoalsAssistsScreen(
789:                 onBack = { screen = subReturn },
790:             )
791: 
792:             is Screen.Weather -> WeatherDetailScreen(
793:                 onBack = { screen = Screen.Home },
794:             )
795: 
796:             is Screen.TeamDetails -> TeamScreen(
797:                 teamName = current.name,
798:                 teamNameAr = current.nameAr.ifBlank { null },
799:                 onBack = { screen = teamReturn },
800:             )
801: 
802:             is Screen.Favorites -> FavoritesScreen(
803:                 matches = matches,
804:                 onOpenMatch = { match ->
805:                     matchReturn = Screen.Favorites
806:                     screen = Screen.MatchDetails(matchKeyOf(match))
807:                 },
808:                 onBack = { screen = Screen.Home },
809:             )
810: 
811:             is Screen.News -> NewsScreen(
812:                 onBack = { screen = Screen.Home },
813:                 onOpenArticle = { item ->
814:                     val link = item.link
815:                     if (link != null) screen = Screen.Article(item.title, link)
816:                 },
817:             )
818: 
819:             is Screen.Article -> ArticleScreen(
820:                 title = current.title,
821:                 link = current.link,
822:                 onBack = { screen = Screen.News },
823:             )
824: 
825:             is Screen.Media -> MediaScreen(
826:                 onBack = { screen = Screen.Home },
827:             )
828: 
829:             is Screen.Quran -> QuranScreen(
830:                 onBack = { screen = Screen.Home },
831:                 onOpenRadios = { screen = Screen.Radio },
832:             )
833: 
834:             is Screen.Radio -> RadioScreen(
835:                 onBack = { screen = Screen.Home },
836:                 onOpenQuran = { screen = Screen.Quran },
837:             )
838: 
839:             is Screen.Athkar -> AthkarScreen(
840:                 onBack = { screen = Screen.Home },
841:             )
842: 
843:             is Screen.Ibtihalat -> IbtihalatScreen(
844:                 onBack = { screen = Screen.Home },
845:             )
846: 
847:             // 0.64.0: شاشات الصوت المستقلة بتفتح على المشغّل المشترك نفسه،
848:             // وشريط التنقل بينهم بيعدي على نفس المسارات.
849:             is Screen.Reciters -> RecitersScreen(
850:                 onBack = { screen = Screen.Home },
851:                 onOpenRoute = openRoute,
852:             )
853: 
854:             is Screen.Waaz -> WaazScreen(
855:                 onBack = { screen = Screen.Home },
856:                 onOpenRoute = openRoute,
857:             )
858: 
859:             is Screen.AllApps -> AllAppsScreen(
860:                 onBack = { screen = Screen.Home },
861:             )
862: 
863:             is Screen.Iptv -> IptvScreen(
864:                 onBack = { screen = Screen.Home },
865:             )
866: 
867:             is Screen.About -> AboutScreen(
868:                 onBack = { screen = Screen.Home },
869:             )
870: 
871:             is Screen.Platforms -> PlatformsScreen(
872:                 onBack = { screen = Screen.Home },
873:             )
874: 
875:             is Screen.Channels -> ChannelsScreen(
876:                 initialFilter = current.matchChannel,
877:                 onBack = { screen = Screen.Home },
878:             )
879: 
880:             is Screen.AudioPlayer -> AudioPlayerScreen(
881:                 onBack = { screen = audioReturn },
882:                 onOpenRoute = openRoute,
883:             )
884: 
885:             // 0.81.0: المشغل شاشة كاملة من الحافة للحافة — مفيش Dialog ولا حواف.
886:             is Screen.Player -> {
887:                 val playing = PlayerLaunch.active
888:                 if (playing == null) {
889:                     LaunchedEffect(Unit) { screen = Screen.Home }
890:                 } else {
891:                     TvPlayerScreen(
892:                         title = playing.title,
893:                         subtitle = playing.subtitle,
894:                         url = playing.url,
895:                         isLive = playing.isLive,
896:                         closeLabel = playing.closeLabel,
897:                         subtitleUrl = playing.subtitleUrl,
898:                         sources = playing.sources,
899:                         onOpenIptv = null,
900:                         onClose = {
901:                             PlayerLaunch.active = null
902:                             screen = playerReturn
903:                         },
904:                     )
905:                 }
906:             }
907: 
908:             is Screen.Settings -> SettingsScreen(
909:                 onBack = { screen = Screen.Home },
910:                 onOpenDiagnostics = { screen = Screen.Diagnostics },
911:                 onOpenIptv = { screen = Screen.Iptv },
912:                 onOpenAbout = { screen = Screen.About },
913:                 onOpenHomeSetup = { screen = Screen.HomeSetup },
914:             )
915: 
916:             is Screen.HomeSetup -> HomeSetupScreen(
917:                 onBack = { screen = Screen.Settings },
918:             )
919: 
920:             is Screen.MatchChannels -> MatchChannelsScreen(
921:                 fixtureKey = current.fixtureKey,
922:                 onBack = { screen = Screen.FixtureDetails(current.fixtureKey) },
923:             )
924: 
925:             is Screen.Diagnostics -> DiagnosticsScreen(
926:                 onBack = { screen = Screen.Home },
927:             )
928:         }
929:         }
930:     }
931:         val readingScreen = screen is Screen.Quran || screen is Screen.Reciters ||
932:             screen is Screen.Radio || screen is Screen.Ibtihalat || screen is Screen.Waaz ||
933:             screen is Screen.Athkar
934:         if (screen !is Screen.Player && screen !is Screen.AudioPlayer && !readingScreen) {
935:             SaqoulaIsland(onOpenRoute = openRoute, modifier = Modifier.zIndex(50f))
936:         }
937:     }
938: }

## ErrorPanel.kt
package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * لوحة الخطأ الموحّدة — 0.21.0
 *
 * كل رسالة خطأ في التطبيق بقت جملة عربية واحدة واضحة (عنوان) + سطر بيقول
 * المستخدم يعمل إيه، وأول زرار دايمًا «حاول تاني». مفيش أي نص تقني هنا:
 * الكود الداخلي (استثناء/رقم HTTP/اسم ملف) مابيوصلش للشاشة.
 *
 * الاستعمال: حطها جوه Box بـbackground()) داكن لما تحتاج تغطي محتوى،
 * أو لوحدها في نص الشاشة الفاضية.
 */
@Composable
fun ErrorPanel(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String = "رجوع",
    extraAction: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.78f)
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, AlertRedSoft.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AlertRedSoft.copy(alpha = 0.14f), RoundedCornerShape(SaqoulaRadius.S))
                .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                color = AlertRedSoft,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = message,
            color = SoftWhite,
            fontSize = SaqoulaType.body,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            if (onRetry != null) {
                ChipButton(label = "حاول تاني", selected = true, onAction = onRetry)
            }
            extraAction?.invoke()
            if (onDismiss != null) {
                ChipButton(label = dismissLabel, onAction = onDismiss)
            }
        }
        Text(
            text = "لو المشكلة كملت، اقفل التطبيق وافتحه تاني — بياناتك وإعداداتك محفوظة",
            color = Muted,
            fontSize = SaqoulaType.caption,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * تحويل أي خطأ داخلي لجملة عربية مفهومة. بيتنادى من الشاشات اللي بتتكلم مع
 * النت أو الملفات، عشان المستخدم مايشوفش نص تقني أبدًا.
 */
object FriendlyError {

    fun noConnection(): String = "مفيش اتصال بالنت دلوقتي. اتأكد إن التلفزيون على الشبكة وجرّب تاني."

    fun slowNetwork(): String = "النت بيتأخر في الرد. جرّب تاني بعد شوية."

    fun serverProblem(): String = "السيرفر بيرجع مشكلة دلوقتي، وده مش من عندك. جرّب تاني بعد شوية."

    fun notFound(): String = "الحاجة اللي بتدوّر عليها مش موجودة أو اتشالت من المصدر."

    fun badData(): String = "البيانات اللي وصلت مش مكتملة، فمش هنعرضها غلط. جرّب تاني."

    fun playback(): String = "الملف ده مش راضي يتشغل على الجهاز. جرّب ملف تاني أو صيغة تانية."

    fun unknown(): String = "حصلت مشكلة مش متوقعة. جرّب تاني."

    /** رقم HTTP → جملة عربية (بدون ما الرقم يبان للمستخدم). */
    fun forHttp(code: Int): String = when {
        code == 404 -> notFound()
        code == 401 || code == 403 -> "المصدر رافض الوصول دلوقتي. جرّب تاني بعد شوية."
        code == 429 -> "المصدر طلب نستنى شوية قبل ما نطلب تاني. جرّب بعد دقيقة."
        code in 500..599 -> serverProblem()
        else -> unknown()
    }
}

/**
 * النسخة اللي الشاشات بتستعملها من 0.22.0: لوحة الخطأ في وسط المساحة الفاضية،
 * بنفس الشكل في كل شاشة، وزرار «حاول تاني» بياخد onRetry اللي بيعيد التحميل بجد.
 */
@Composable
fun ErrorPanelState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String = "رجوع",
) {
    Box(
        modifier = modifier.fillMaxSize().padding(SaqoulaSpace.S16),
        contentAlignment = Alignment.Center,
    ) {
        ErrorPanel(
            title = title,
            message = message,
            onRetry = onRetry,
            onDismiss = onDismiss,
            dismissLabel = dismissLabel,
        )
    }
}


## ScreenStates signatures
64: fun TvSolidHeader(
108: fun TvStateButton(
140: fun TvEmptyState(
205: fun TvErrorState(
225: fun TvLoadingState(

## ErrorLog signatures
23: object ErrorLog {
53: fun install(context: Context) {
78: fun log(tag: String, message: String, error: Throwable? = null) = write(tag, message, error)
81: fun network(target: String, message: String, error: Throwable? = null) =
85: fun json(target: String, message: String) = write("JSON", "$message — $target", null)
88: fun tail(maxLines: Int = 20): List<String> {
101: fun sizeBytes(): Long = file?.let { if (it.isFile) it.length() else 0L } ?: 0L
104: fun clear() {
116: private fun write(tag: String, message: String, error: Throwable?) {
135: private fun rotate(target: File) {
143: private fun readTail(target: File): String {