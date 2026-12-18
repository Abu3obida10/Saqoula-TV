p = 'app/src/main/java/com/saqoula/tv/ui/MatchExtras.kt'
s = open(p, encoding='utf-8').read()
s = s.replace('"أهداف " + status?.goalsFor ?: 0', '"أهداف " + (status?.goalsFor ?: 0)')
s = s.replace('" / عليه " + status?.goalsAgainst ?: 0', '" / عليه " + (status?.goalsAgainst ?: 0)')
open(p, 'w', encoding='utf-8').write(s)
print('fixed')
