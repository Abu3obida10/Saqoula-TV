import pathlib

p = pathlib.Path('app/src/main/java/com/saqoula/tv/data/FixturesRepository.kt')
t = p.read_text(encoding='utf-8')
bad = ''' * و`satellites` (قمر + تردد) زي ما وكيل البيانات بيكتبهم في fixtures.json.
 */
 *
 * 0.86.0 — بيقرا كمان `results` (المباريات المنتهية في آخر الأيام) جنب `matches`،
 * عشان شاشة «كل المباريات» تعرض الأيام اللي فاتت وفلتر «انتهت» يشتغل.
 */
'''
good = ''' * و`satellites` (قمر + تردد) زي ما وكيل البيانات بيكتبهم في fixtures.json.
 *
 * 0.86.0 — بيقرا كمان `results` (المباريات المنتهية في آخر الأيام) جنب `matches`،
 * عشان شاشة «كل المباريات» تعرض الأيام اللي فاتت وفلتر «انتهت» يشتغل.
 */
'''
assert bad in t, 'comment anchor'
p.write_text(t.replace(bad, good, 1), encoding='utf-8')
print('FixturesRepository comment fixed')
