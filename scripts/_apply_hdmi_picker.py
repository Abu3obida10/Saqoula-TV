#!/usr/bin/env python3
"""0.90.x: إعدادات HDMI 1/2 — اختيار التطبيق اللي يفتح مع كل مدخل + القايمة الكاملة."""
import base64, json, pathlib, re, zlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
PAYLOAD_Z = "eNrtPGtv3EaSf4UrBAGZzFGasb3wCqd4JdmKhfULHl2CRRQI9EyPhmsOOSE5shSvgPgZrzdfDrff7r4Ft3574SRYn3Pf/CtmvuaXXFU1H91k8zWSkwVuBVuaIauru6urq+vZNxd8NnasHltY1m4uWOPxYuD3FkeW7S7+wdqzFnveaDGwvvAmjrUY7i1O7MXz3oh1ez5jrnk9hFaffbZgj8aeH2oAa0awZrhn9q3QMs/Cr3WrN2TbbhkU27N7bHU83nYXWtrR8Z3vj2zAFnRDz6/f8+ct7bMFDX4uWBMXuuifGwxYL9T/zbVDQ7u57WrRz8DeDyc+O8tCy3YCbUVDmmxID03Hs/q6wdsc8mm9I9T4Z3FRWzJ/s2TuL2vTR7O706fT19PHs4ez2/R1dm/6Eh49mr7S4Mud2V0Nnvxt+hI+nD97cVPTu0PLZ/0rPhswn7k9Fhgmx1s1XInQfGA9zw3ZfihMnej623UPViGwrjmwIGPf3rNCpg0mLqFYm4Sh5+q2O56Ey1o39G13N+lnz3K0CCnQ44LXs5x1/tXsTXwYbxjD+drA600C1teuHWg+G7HRNeZrN7XRJMR+uyH0eXmgDywnYEZMOkQfDK0xA+RXvYnbZ/11z3eZ38WHepczzFWrb08CsxtNa83b11MqjLy+PbChqxXtYvQxfYk/Jo3rgj0I9WiELZgSdsLxQkN1PwmCsc+CYA2G12N69l1gf8n0G3Y/HAKeUyfN/rilDZm9O0R6ncDv2RbXrN71XR8nq9sDLR6ToX3sOX2z540PdMsZDy1ovmR2Tg0MjQHFtHXL71+y9g5anF45pJ7fZ76MsAOd88ZtGlauN/7ygu2yAqyeu4Hw60PL3YWFvZks8Ypmh6YdbERfDzPteo7du46rDk28MXORzTaRv2IGhcHgV+CDVtqU3rnhqmPvuiP4AL0kn811+MX8CFraBluAT5cHELHr9gLtsPeor+2FlgzU8xwPuaaALF1vEH46tEOWaTaAUXZh0aFlu20GY8XrT+P130i+mGuAOAM6svaR9siA7cyrADv3rTG8og0jvE73NvyTd7OS1MvaukRz9Ra33L4NMpkG49hBCDsVpeY/tODoDb2AuSimJUE4hv1l7bINz+dDM7ItLljXmAPN4r50/lhiKmQK/hjYfM2x3Ou6YWjuxHE4d2RkL2KEMSbcHWGUjol/yrp/yrqjyrp1z5mM3Iy0G3q+/SXgs5wydOcTKOcgI232mB/asEFXfR8nHyNIv8kjKuFGc2A7zkVr/1NkEt2Avdjvg1TQ0yECMK6VIUo0cYYFEr22VD+CZK8h3RtK+AopXyHpBWmfF0tciP1qhWRSjoL4szoJPZxKATUFigoYW2rACoriJ6RqQWuBqKfVNCVC2e5GCniqGLBoAboMziT1IsSTpU0Brbbiz2rOrs/hBQ3Z/hhOVGgW+hMVm2WWVZAph/LxbuPoXNg285/vgnkCBsiD2Cj5HoySl9O/ze7Bg8RCEWwXAPqKNhrAfA02y+w+t27+e/oGzJdH9P/p9BsNwO/PbsHHFwA2fQPN/qRNX88ezO6aSf9Jv7yr2UNuDt2CP3+fPdSm38avhe7vTX/AXziuF4vpt2fTx2m3d2BYd5NOvwcE+P+JJg8ynjF+eZkMq7kGIekEl7wwUgu099/PqQNouK0TaE4nMEDvAIPSrVC+EnsYf7YXgGh3iV7fze5w2iCdYLr3pi/gY0S8x7BWD8nCjFcrJehPX/0FH9FKJSZoQp4Uv9D4FTS8N3swfUpSNrai+YD4itwmGr/CFeSIE1K/LB2GkuHULAYtfuSWclubPegkzJLvj6ALR/85ULSWj6XLwhD2T5Dxs8TKagC2uO2552GdPP+gXGfli/mvfEN+hBqk4I04FmQxoiEw4BVQRJgPXFuKJ0Jw5iOdnxyHovOl6Gd7wQ6A2/vbC9q/fKRt0ucuH7vuuZdBLm2xAMUx/8IB8FELnsBWYfQKPxgyI73zzso7QrLxbnAHp51IWBAt0hY2ODy7maE1qofaoSFSMeGgCF86oRZuZWTO57CRH05foazCr7ht78One/D3Drx4wkFnt0COws5Ar5G8jziv89fJ5tA62oe4o54D4seA+uQpDeTlIxCUhNEQNvE/8BDVw+Mr1Yq1P5IF8WBTaaJwv92FAwa+JXLvjSY74T5Unhb3p/+Dc42IltsfxQd2bCSjg1PrOVYQ5CaDMt/ux+d0i86A0A4dJj8awtmfHObZPUN9SUaAyJRnTIeFwKl0egF357dBdGDxFpfBAHCsgwIlkSNZ4X8L9B3PXXfgdFNuDzKaDwsbEmifWpIZrRxuCo4bUpdMADwJb8P5Hy/yMvAErCohKxEAqmGqoQ+PosC9K374/PNDYAmX3agXO8DuF2UthQ62hUjXUfnnSf/k3nuQDL5no8lOZqsZqZyF7zfpT+HrnMs7C7kPoOh4YqY/cUN7xMxdFn5iORNWDSkfd9XwQYJ521384ANYvg+O4s+P9KyMio3KWtSsWJtGzZT3H/X7EkXw7D6sepZgpPOh+qdFi7aD/LwDfBCgcoz930b9h6Q3wZGSeAc6ep6ZFXWoJ8r4ivb2WYlEjNR42mqveJPpk7f/C7sP1PD7qMz/AE9/gH7LdEycF3/2LVoKFPGIZv2Cfj/JaC2g5CNiJNt3QHmiNJwtEZJX07+SMvwQu32IQgC6fiZbIxHRf8QzjYt8nN4TjQsNGsDitutd+wPsSlmfR0OKb2rgX1A8cDNeuXpuo0vOiBz9txc4cLzz00a/O/f7HRz5TptaUov2TrQDazTrpM06YjNZDWyj+pfRHQFqQRBZcR/A+nLbTsO2/DHapmL4KTFJJb8EHxu6XVPIlkATQwbtFIN2UsdqZGJ+EDGPzOPyVk3tkrfP2sCxZEi8fdaBjyL3VzC7YRKfxNPOmoqJgI4/aCuyU5mgTHg1AstxBdcT1BgjmjE5U4hOImmB0lXGfiseyCVrxHIegMTQdJiF1q4AG42k1hhv5jUOXCTCKr+SvJ/psrU4rNDbIZ+yAnO7Cea2AnOGRZCQCOPX9puQd45l3biocSb7IcOAXM6WHRkom5HtSCcir0jGs7Eo+T1kXstEGYQJqBY//nAmG9YQV1+IbXCvREYNih6GYJtm1gj5aWS5gAiVp2hIsefkIn+Rb2G7Aw/Ao4Z4qIOUdeyehYrQJrwUR9fSloxsxEzVjhyXOqI2zNDjs9aNiH9Ne0BTBPVSQC0pbBqg6Q01nfm+5y9r5/Z7bIx4cxwv0+ZQwQOJoVGuOMDTrzSYBI/wc2UJRMgVPsDpf3J94RVYSW/Igxg70OAEjeyYW3S2/Xn6KMsiec9TJZ+seR4JhkZ8Qs5qWbzUZwfOCiGPMyiYS1hnNYnEwSl0/DPLEgqYHAaiGqGamyuwczWN+IxNq9/fcKzdQOcjMTcurH68s7q+tfnJ5tbvdy6d+3Rna7X7O6POJozpHISWH66CNbFnhwc67ydDFmSjeWaXmUOW6cWYsHhaC0x3nR0oTsXsdMag2wZJ/gouW7SRoXkkc03PPzcawwQN6dSqNxfEUDJ2tUNdGDrZYBP12apYmcx0WN8OMRw2kWZFGA0TlEbnQJ+L9zAnqN7iSANKFTSVabGSCVMCg+FyZOF00oFbMSrz4uWz53auXN38ZHXrnEHW70JNjyv3vXGjODJLfzuwwf69PA43XT1nuQ0woEyi33SsAw90lXP7YwYswTDCeIEerY7t5WWytw0yw9Vm7sTOG7n7phXtpKTDNWh9Hl47KMSK7ElhVJsj1MzrQKYB8nrgFPquBZrEpWtBR3QUYr5Nmq15+03AeRS7eYtuzxs3ms6G49246t1o0uQKj1iTRyBo0rBhP13gyJorGbWIAo/nKdg5R0MMrM7RjAKdTdoNGw8wyhJo0iRoOJkbDWbx5YG569t982P4tc4cJ2jY7gJ8+iRKqUAcDZvbIRsFmhVo+G0Tv9RCQEktZj6xqFZjEuBrVmD3MDK+YTOnX+04E3PDqmDlXNZf0t0XB8aaOAaLICe2maTZlEKl2VolQJRYYVKe0VX2BYifsFaDQdMGcqZTaYNd3xoP7V6AAtjz64F2PQf2TSV8ItlJW+3CXikn9NixwoHnj0wxl7C0BTE1JouYaZJIdYMgPHCYmSSIlDaYgPpl9sfVMIECBtSPEfCsb1vOCT4p7LSL3VcAb4kzVyXWo+vyKoMR2BhWrpuDf9ScfqTgkKFgiPL3agOeh6WpBD7L2LgWVsxGqgTCnKxKoIuTkFWjkjIq60LT+V8XeOtgXAM2TmtLIK97oWO7yI2gYYaYhGb2Gew7VaRjdpu8V2+fpeFV9OonLvZsTsZfctEPcsy/fRaFY7PBWHS4Pk7jsLfhLYUnaBBF0ePIbcJzfp5o+vRbfDV7MLsP3z6MPW4fYmzjxfSZMf0Ghg1j4elF84QxhDiEmKlE7hgejrnPaSIHCBQ1HDiSikhFSo/Z13H8QUq4lpK/xAQFbqDxYOgy9M4dfQbmMaBF2IrfR1kLCYgI0ThTW12OUlaFEhukBZmIST6nEMHPMVVlRB8Z5BGmFPx9+uP0tRAeanNXK33uqJfAjH2w+BZzqqRFr8pK41losZ8O4GpEvkwpYTVOqyQ5IzwXs1CX5ETI2imJkT8hyRdEWavHsfzthTYmTxTkv5H/PZdMI6fBJJ8r+ulU9NNp0A85NkpLEtIRRCl7UpAkCuLRYDIPf+a9hHDOL1OGgE2IQpRikM+nlvovySGO5qgeoSIdGbZ5Q3EM8r7GjjJiv155TCnKWkz888mejtJFdL4cZ5ZlohXlgIgJ0fnp035OU6ObVRA1SjoWhhk5O4qLAwqz+wPURfprB7qom5jd00bjOoE6mHLcQRw5tMd6vCOSEyGrRKAs8dxVOgQpYyjZlnpcY2EU4M5zg9BbQ8ZUFh0EzIFjkTKZsgyhgBZnoc46kre2FLqMK0qKUqpUOVLJIdV4ropuDsurFOoR/fn01ezfp4+1qmqOalLFMy7M9VLvUhjDY5g7pSLWS1tJcuLj4RZ3SZtf6iGSPHWkTQFdk/mWlRk1Wq1Mslrp2ZoeGmlMJEroWtaElprgrDX15JhMtn2uhqlGVZsk/oprzNLCscoCu4tGQVkZrx/jhWJzYFFWPMnSsA06TyxKcy8lUTm3wD1pqKrHqk9zWt6Co678JBMsVaBk/2C+slgjVyGnG01YNBU6tMEySl4sotOQt1x0FTPicsKHAksmiiCXRqAHFmiA774Q/gpsh6r60NHx1IcKXdUqERU2Y3Fd3o0hc4tkeXKMAm1VVaInlgZGUVkYpzo0lP1KheJZgKyWmjS4aIXob/kZGIuTPJK4gBYPpWS2f/yjVlTLOh8dY2q8/772K5GmgpeolPzpgOKVKCck96cdNxGPpSg32rG6kQNTCut2h04AQUL/OlOwOmfxbj1jKl4B1E9++q//0N4jSQZaA1HaURRpirZI2rrZTQYn577JICOfY79iok/JPpXUlYJ61PLRPH8Gr+fg3r/pN9yVeDQHYFSwYnJY/Hxn+j0ilSrKcHY/EsRDzCmO0owp6Tr2a9LMZl9PH9Xz7BXUYqj8F1GtReYAEospjsdHISQ90C6iXvkmShHZboAV5bQjhbNODkBEBZE4dXyR8w/SiHjX9W9z8LUvJqyqZo7yhsRuQJMEykvD1QlPK51KLm/2BohyPBoJUJkxSxAlDpAEd1XqawJo8pHClKzxWFkTA8+5x4fKKixoyYcBM9l1gXTrFhXkYOKXAeJcLb4RiZjoV42qRuFLSmw/CElEy9whhzh1aYH6bGBNnCatMn7peIVN6v2yf2niOLpxRpxlzsWWtKG63ijJLLeIFDvR251sVqo/cdcxXwvz2m4KkzZ9Plj6Ip8+Mq2qLnriHZ9eyqVpx7xiB8mY5cGI1CwYTrKdG181kqaVlNpkeDrpS/sbnaXVdgeIZ5Se1YmUeUeXZVTOK29wLpm/Oa1SOuWMnGIwgRhxDHMe0zJvpKr045OnBsbc2MWlOFS8j/Wl9smqKzzyjsi571NIjOCS5Y/TbXJXmzR2gbaXMlNTTq/Z/RpyjaqsApV5viqsb4Ue11lqfm1GyZUZqvW6wbm9PTimuy/yoqfxdk34k0wr/URnKX8V0TG4jLpGKc453EflGNXWyVKVdVLKtPHZwVWZ8ohNxXU8RYxO2nhanygr9z999ddCVq+KilbwfvtEMe/XvIynwcU8Ndy0h+rHcppdCWEpPTxWO1tlRdGUpsaNZAqLcM2Y30xQ0jAA7nIYEqR4t4orTLlJsc2QJCvFVgM/ieLFS43O3BoZJd0ArsDz1/xJMCQkcSqZjvKvrOHcV/WoHObqevlsjOop3g8gBaQi9aVYR6a7DSjzV09GyfNlddrGxv+7U7QkVvQOgnTZQF3EuWWRukKKy+aIqGkbhZcdVEWyjhT4E10A+jwEM+a+/6CxPsRza0qvAaI8H8G3Mn2O7pTpd5r+3s3U9MFE8EOhvZEU4McJQW/ITfO1Rpk6j6ev8Zqqx1IcTy4Ur1TFys6lGvfH/VyKVT2xc1ohdjImcZE9HGtuJfKIG4etOhZcoQpSoX4IrlOlQYxXVcXpXZm7aRL/YuxdFWBhqzxFX970OdWOc62mVHWpq7aILPLrcpVlzpvuGmg6NbWc6kOyOOsmWw6hF+4usNZxvEndhblh74MoO23MfT1f9aaKODMq+wFMUgGQfs0LQ28Ej08WaNmNj8bTJYgaxHtPN9X6k2oSnReYrCS+UKpzJL2RuxqzTkHt0ChxQ2aOrS3bYRXGgkWJffC7SgNPD+rsiFaSs7tK4U9ZBCWEAo/sL6Q7S9WOwqKfIo0gdQRWXENWvHWKuqrAV0ET1FJBSSjXQtTaiOo+hAxNjWqciZKSuLCN+WdU3/g6rHtnE93m8BJvm8H4laCa3BLvt5ECWzyapYxS8az0N6RwYWDo7TMM66W3AWDQ6a7qtgDQVqDhazMfPsrmPcj7zsIs1aSuoyj3oVHOAzHML5nycNGoTh4azZE8FGlB7aUmt1eL6QVz3liN8fU0Vltye7UM+PPdZM2XvCRmnj0Qj3QLdcMbqCW5XKSC0m3lJ/g5OZcCGh8YNjQuvWmZyr0LDr1rdjiyovOOMJXrIWdZ0PPtcWQlJvKxvBEVzwG4WEsHulPYQG0SiVVtWRQeWNW2Xxq1DK3rTG8bx+P37pTYWtWacA0tuDLuWWJjnczYWNWJIEULfxypHp36qR4FdkaDm7Qb+6qKjNxM7DOdfMO74+Wzt/T6+ALWKynOmTPUcmxXxEt6zMLh4f8BeJ6Sdg=="

def main() -> None:
    payload = json.loads(zlib.decompress(base64.b64decode(PAYLOAD_Z)).decode("utf-8"))
    for rel, content in payload["new"].items():
        target = ROOT / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(content, encoding="utf-8")
        print("wrote", rel, len(content))
    for rel, pairs in payload["replace"].items():
        path = ROOT / rel
        text = path.read_text(encoding="utf-8")
        for old, new in pairs:
            count = text.count(old)
            if count != 1:
                raise SystemExit(f"ANCHOR COUNT {count} in {rel}: {old[:120]!r}")
            text = text.replace(old, new, 1)
        path.write_text(text, encoding="utf-8")
        print("patched", rel, len(text))
    # رفع النسخة فوق أي رقم على main وقت التشغيل
    gradle = ROOT / "app" / "build.gradle.kts"
    text = gradle.read_text(encoding="utf-8")
    m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
    m_name = re.search(r'versionName\s*=\s*"([0-9]+)(?:\.([0-9]+))?(?:\.([0-9]+))?"', text)
    if not m_code or not m_name:
        raise SystemExit("version fields not found")
    code = int(m_code.group(1)) + 1
    major = int(m_name.group(1)); minor = int(m_name.group(2) or 0); patch = int(m_name.group(3) or 0) + 1
    name = f"{major}.{minor}.{patch}"
    text = text[:m_code.start()] + f"versionCode = {code}" + text[m_code.end():]
    m_name = re.search(r'versionName\s*=\s*"[^"]*"', text)
    text = text[:m_name.start()] + f'versionName = "{name}"' + text[m_name.end():]
    gradle.write_text(text, encoding="utf-8")
    print("version", name, code)
    for rel in ("scripts/_apply_hdmi_picker.py", ".github/workflows/_apply_hdmi_picker.yml"):
        target = ROOT / rel
        if target.exists():
            target.unlink()
            print("removed", rel)

if __name__ == "__main__":
    main()
