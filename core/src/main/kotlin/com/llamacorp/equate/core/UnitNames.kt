package com.llamacorp.equate.core

/** One lexicon for search, the spoken/typed converter, accessibility and display.
 * The English catalog names are stable keys. Identical volume and cooking units share a row.
 */
object UnitNames {
    private val languages = listOf(AppLanguage.HANT, AppLanguage.ES, AppLanguage.FR,
        AppLanguage.DE, AppLanguage.PT, AppLanguage.JA, AppLanguage.KO)
    private val localized = """US dollar|美元|Dólar estadounidense|Dollar américain|US-Dollar|Dólar americano|米ドル|미국 달러
Euro|歐元|Euro|Euro|Euro|Euro|ユーロ|유로
Canadian dollar|加幣|Dólar canadiense|Dollar canadien|Kanadischer Dollar|Dólar canadense|カナダドル|캐나다 달러
Pound sterling|英鎊|Libra esterlina|Livre sterling|Pfund Sterling|Libra esterlina|英ポンド|영국 파운드
Japanese yen|日圓|Yen japonés|Yen japonais|Japanischer Yen|Iene japonês|日本円|일본 엔
Chinese yuan|人民幣|Yuan chino|Yuan chinois|Chinesischer Yuan|Yuan chinês|中国人民元|중국 위안
Australian dollar|澳幣|Dólar australiano|Dollar australien|Australischer Dollar|Dólar australiano|豪ドル|호주 달러
Hong Kong dollar|港幣|Dólar de Hong Kong|Dollar de Hong Kong|Hongkong-Dollar|Dólar de Hong Kong|香港ドル|홍콩 달러
Swiss franc|瑞士法郎|Franco suizo|Franc suisse|Schweizer Franken|Franco suíço|スイスフラン|스위스 프랑
Indian rupee|印度盧比|Rupia india|Roupie indienne|Indische Rupie|Rupia indiana|インドルピー|인도 루피
Singapore dollar|新加坡元|Dólar de Singapur|Dollar de Singapour|Singapur-Dollar|Dólar de Singapura|シンガポールドル|싱가포르 달러
South Korean won|韓元|Won surcoreano|Won sud-coréen|Südkoreanischer Won|Won sul-coreano|韓国ウォン|대한민국 원
New Zealand dollar|紐西蘭元|Dólar neozelandés|Dollar néo-zélandais|Neuseeland-Dollar|Dólar neozelandês|ニュージーランドドル|뉴질랜드 달러
Brazilian real|巴西里亞爾|Real brasileño|Réal brésilien|Brasilianischer Real|Real brasileiro|ブラジルレアル|브라질 헤알
Czech koruna|捷克克朗|Corona checa|Couronne tchèque|Tschechische Krone|Coroa tcheca|チェココルナ|체코 코루나
Danish krone|丹麥克朗|Corona danesa|Couronne danoise|Dänische Krone|Coroa dinamarquesa|デンマーククローネ|덴마크 크로네
Hungarian forint|匈牙利福林|Florín húngaro|Forint hongrois|Ungarischer Forint|Florim húngaro|ハンガリーフォリント|헝가리 포린트
Indonesian rupiah|印尼盾|Rupia indonesia|Roupie indonésienne|Indonesische Rupiah|Rupia indonésia|インドネシアルピア|인도네시아 루피아
Israeli new shekel|以色列新謝克爾|Nuevo séquel israelí|Nouveau shekel israélien|Israelischer Schekel|Novo shekel israelense|新シェケル|이스라엘 신 셰켈
Icelandic króna|冰島克朗|Corona islandesa|Couronne islandaise|Isländische Krone|Coroa islandesa|アイスランドクローナ|아이슬란드 크로나
Mexican peso|墨西哥披索|Peso mexicano|Peso mexicain|Mexikanischer Peso|Peso mexicano|メキシコペソ|멕시코 페소
Malaysian ringgit|馬來西亞令吉|Ringgit malasio|Ringgit malaisien|Malaysischer Ringgit|Ringgit malaio|マレーシアリンギット|말레이시아 링깃
Norwegian krone|挪威克朗|Corona noruega|Couronne norvégienne|Norwegische Krone|Coroa norueguesa|ノルウェークローネ|노르웨이 크로네
Philippine peso|菲律賓披索|Peso filipino|Peso philippin|Philippinischer Peso|Peso filipino|フィリピンペソ|필리핀 페소
Polish złoty|波蘭茲羅提|Esloti polaco|Zloty polonais|Polnischer Złoty|Zlóti polonês|ポーランドズロチ|폴란드 즈워티
Romanian leu|羅馬尼亞列伊|Leu rumano|Leu roumain|Rumänischer Leu|Leu romeno|ルーマニアレウ|루마니아 레우
Swedish krona|瑞典克朗|Corona sueca|Couronne suédoise|Schwedische Krone|Coroa sueca|スウェーデンクローナ|스웨덴 크로나
Thai baht|泰銖|Baht tailandés|Baht thaïlandais|Thailändischer Baht|Baht tailandês|タイバーツ|태국 바트
Turkish lira|土耳其里拉|Lira turca|Livre turque|Türkische Lira|Lira turca|トルコリラ|튀르키예 리라
South African rand|南非蘭特|Rand sudafricano|Rand sud-africain|Südafrikanischer Rand|Rand sul-africano|南アフリカランド|남아프리카 랜드
Square inches|平方英吋|Pulgadas cuadradas|Pouces carrés|Quadratzoll|Polegadas quadradas|平方インチ|제곱인치
Square feet|平方英尺|Pies cuadrados|Pieds carrés|Quadratfuß|Pés quadrados|平方フィート|제곱피트
Square yards|平方碼|Yardas cuadradas|Yards carrés|Quadratyard|Jardas quadradas|平方ヤード|제곱야드
Acres|英畝|Acres|Acres|Acre|Acres|エーカー|에이커
Square miles|平方英里|Millas cuadradas|Milles carrés|Quadratmeile|Milhas quadradas|平方マイル|제곱마일
Square centimeters|平方公分|Centímetros cuadrados|Centimètres carrés|Quadratzentimeter|Centímetros quadrados|平方センチメートル|제곱센티미터
Square meters|平方公尺|Metros cuadrados|Mètres carrés|Quadratmeter|Metros quadrados|平方メートル|제곱미터
Hectares|公頃|Hectáreas|Hectares|Hektar|Hectares|ヘクタール|헥타르
Square kilometers|平方公里|Kilómetros cuadrados|Kilomètres carrés|Quadratkilometer|Quilômetros quadrados|平方キロメートル|제곱킬로미터
Square millimeters|平方毫米|Milímetros cuadrados|Millimètres carrés|Quadratmillimeter|Milímetros quadrados|平方ミリメートル|제곱밀리미터
Square decimeters|平方公寸|Decímetros cuadrados|Décimètres carrés|Quadratdezimeter|Decímetros quadrados|平方デシメートル|제곱데시미터
Square micrometers|平方微米|Micrómetros cuadrados|Micromètres carrés|Quadratmikrometer|Micrômetros quadrados|平方マイクロメートル|제곱마이크로미터
Ares|公畝|Áreas|Ares|Ar|Ares|アール|아르
Chinese mu|市畝|Mu chino|Mu chinois|Chinesisches Mu|Mu chinês|中国ムー|중국 무
Roods|英制路得|Roods|Roods|Rood|Roods|ルード|루드
Meters|公尺|Metros|Mètres|Meter|Metros|メートル|미터
Feet|英尺|Pies|Pieds|Fuß|Pés|フィート|피트
Centimeters|公分|Centímetros|Centimètres|Zentimeter|Centímetros|センチメートル|센티미터
Inches|英吋|Pulgadas|Pouces|Zoll|Polegadas|インチ|인치
Kilometers|公里|Kilómetros|Kilomètres|Kilometer|Quilômetros|キロメートル|킬로미터
Miles|英里|Millas|Milles|Meilen|Milhas|マイル|마일
Millimeters|毫米|Milímetros|Millimètres|Millimeter|Milímetros|ミリメートル|밀리미터
Yards|碼|Yardas|Yards|Yards|Jardas|ヤード|야드
Nautical miles|海里|Millas náuticas|Milles marins|Seemeilen|Milhas náuticas|海里|해리
Nanometers|奈米|Nanómetros|Nanomètres|Nanometer|Nanômetros|ナノメートル|나노미터
Micrometers|微米|Micrómetros|Micromètres|Mikrometer|Micrômetros|マイクロメートル|마이크로미터
Decimeters|公寸|Decímetros|Décimètres|Dezimeter|Decímetros|デシメートル|데시미터
Picometers|皮米|Picómetros|Picomètres|Pikometer|Picômetros|ピコメートル|피코미터
Femtometers|飛米|Femtómetros|Femtomètres|Femtometer|Femtômetros|フェムトメートル|펨토미터
Angstroms|埃|Ángstroms|Angströms|Ångström|Angströms|オングストローム|옹스트롬
Furlongs|弗隆|Furlongs|Furlongs|Furlongs|Furlongs|ハロン|펄롱
Fathoms|英尋|Brazas|Brasses|Faden|Braças|ファゾム|패덤
Chains|鏈|Cadenas|Chaînes|Chains|Correntes|チェーン|체인
Thousandths of an inch|密耳|Milésimas de pulgada|Millièmes de pouce|Tausendstel Zoll|Milésimos de polegada|千分の一インチ|천분의 일 인치
Chinese chi|市尺|Chi chino|Chi chinois|Chinesisches Chi|Chi chinês|中国尺|중국 척
Astronomical units|天文單位|Unidades astronómicas|Unités astronomiques|Astronomische Einheiten|Unidades astronômicas|天文単位|천문단위
Light-years|光年|Años luz|Années-lumière|Lichtjahre|Anos-luz|光年|광년
Parsecs|秒差距|Pársecs|Parsecs|Parsec|Parsecs|パーセク|파섹
Kilograms|公斤|Kilogramos|Kilogrammes|Kilogramm|Quilogramas|キログラム|킬로그램
Pounds|磅|Libras|Livres|Pfund|Libras|ポンド|파운드
Grams|公克|Gramos|Grammes|Gramm|Gramas|グラム|그램
Ounces|盎司|Onzas|Onces|Unzen|Onças|オンス|온스
Milligrams|毫克|Miligramos|Milligrammes|Milligramm|Miligramas|ミリグラム|밀리그램
Metric tons|公噸|Toneladas|Tonnes|Tonnen|Toneladas|トン|톤
Stones|英石|Stones|Stones|Stone|Stones|ストーン|스톤
Carats|克拉|Quilates|Carats|Karat|Quilates|カラット|캐럿
Chinese jin|市斤|Jin chino|Jin chinois|Chinesisches Jin|Jin chinês|中国斤|중국 근
Grains|格令|Granos|Grains|Gran|Grãos|グレーン|그레인
Micrograms|微克|Microgramos|Microgrammes|Mikrogramm|Microgramas|マイクログラム|마이크로그램
Nanograms|奈克|Nanogramos|Nanogrammes|Nanogramm|Nanogramas|ナノグラム|나노그램
Troy ounces|金衡盎司|Onzas troy|Onces troy|Feinunzen|Onças troy|トロイオンス|트로이온스
Short tons|短噸|Toneladas cortas|Tonnes courtes|US-Tonnen|Toneladas curtas|ショートトン|미국 톤
Long tons|長噸|Toneladas largas|Tonnes longues|Britische Tonnen|Toneladas longas|ロングトン|영국 톤
Chinese liang|市兩|Liang chino|Liang chinois|Chinesisches Liang|Liang chinês|中国両|중국 냥
Pennyweights|英錢|Pennyweights|Pennyweights|Pennyweight|Pennyweights|ペニーウェイト|페니웨이트
Degrees Celsius|攝氏度|Grados Celsius|Degrés Celsius|Grad Celsius|Graus Celsius|摂氏|섭씨
Degrees Fahrenheit|華氏度|Grados Fahrenheit|Degrés Fahrenheit|Grad Fahrenheit|Graus Fahrenheit|華氏|화씨
Kelvin|克耳文|Kelvin|Kelvins|Kelvin|Kelvin|ケルビン|켈빈
Degrees Rankine|蘭氏度|Grados Rankine|Degrés Rankine|Grad Rankine|Graus Rankine|ランキン度|랭킨
Degrees Réaumur|列氏度|Grados Réaumur|Degrés Réaumur|Grad Réaumur|Graus Réaumur|レオミュール度|레오뮈르
Degrees Newton|牛頓溫標|Grados Newton|Degrés Newton|Grad Newton|Graus Newton|ニュートン度|뉴턴 온도
Degrees Delisle|德利爾溫標|Grados Delisle|Degrés Delisle|Grad Delisle|Graus Delisle|ドリル度|들릴
Degrees Rømer|羅默溫標|Grados Rømer|Degrés Rømer|Grad Rømer|Graus Rømer|レーマー度|뢰머
Millikelvin|毫克耳文|Milikelvin|Millikelvins|Millikelvin|Milikelvin|ミリケルビン|밀리켈빈
Microkelvin|微克耳文|Microkelvin|Microkelvins|Mikrokelvin|Microkelvin|マイクロケルビン|마이크로켈빈
Kilokelvin|千克耳文|Kilokelvin|Kilokelvins|Kilokelvin|Quilokelvin|キロケルビン|킬로켈빈
Liters|公升|Litros|Litres|Liter|Litros|リットル|리터
US gallons|美制加侖|Galones de EE. UU.|Gallons US|US-Gallonen|Galões dos EUA|米ガロン|미국 갤런
Milliliters|毫升|Mililitros|Millilitres|Milliliter|Mililitros|ミリリットル|밀리리터
US fluid ounces|美制液量盎司|Onzas líquidas de EE. UU.|Onces liquides US|US-Flüssigunzen|Onças fluidas dos EUA|米液量オンス|미국 액량온스
Cubic meters|立方公尺|Metros cúbicos|Mètres cubes|Kubikmeter|Metros cúbicos|立方メートル|세제곱미터
Cubic feet|立方英尺|Pies cúbicos|Pieds cubes|Kubikfuß|Pés cúbicos|立方フィート|세제곱피트
Cubic centimeters|立方公分|Centímetros cúbicos|Centimètres cubes|Kubikzentimeter|Centímetros cúbicos|立方センチメートル|세제곱센티미터
Cubic inches|立方英吋|Pulgadas cúbicas|Pouces cubes|Kubikzoll|Polegadas cúbicas|立方インチ|세제곱인치
US quarts|美制夸脫|Cuartos de EE. UU.|Quarts US|US-Quart|Quartos dos EUA|米クォート|미국 쿼트
Imperial gallons|英制加侖|Galones imperiales|Gallons impériaux|Britische Gallonen|Galões imperiais|英ガロン|영국 갤런
US pints|美制品脫|Pintas de EE. UU.|Pintes US|US-Pints|Pintas dos EUA|米パイント|미국 파인트
Imperial pints|英制品脫|Pintas imperiales|Pintes impériales|Britische Pints|Pintas imperiais|英パイント|영국 파인트
Oil barrels|石油桶|Barriles de petróleo|Barils de pétrole|Barrel Erdöl|Barris de petróleo|石油バレル|석유 배럴
Cubic yards|立方碼|Yardas cúbicas|Yards cubes|Kubikyard|Jardas cúbicas|立方ヤード|세제곱야드
Microliters|微升|Microlitros|Microlitres|Mikroliter|Microlitros|マイクロリットル|마이크로리터
Centiliters|厘升|Centilitros|Centilitres|Zentiliter|Centilitros|センチリットル|센티리터
Deciliters|分升|Decilitros|Décilitres|Deziliter|Decilitros|デシリットル|데시리터
Kilometers per hour|公里每小時|Kilómetros por hora|Kilomètres par heure|Kilometer pro Stunde|Quilômetros por hora|時速キロメートル|시간당 킬로미터
Miles per hour|英里每小時|Millas por hora|Milles par heure|Meilen pro Stunde|Milhas por hora|時速マイル|시간당 마일
Meters per second|公尺每秒|Metros por segundo|Mètres par seconde|Meter pro Sekunde|Metros por segundo|秒速メートル|초당 미터
Knots|節|Nudos|Nœuds|Knoten|Nós|ノット|노트
Feet per second|英尺每秒|Pies por segundo|Pieds par seconde|Fuß pro Sekunde|Pés por segundo|秒速フィート|초당 피트
Centimeters per second|公分每秒|Centímetros por segundo|Centimètres par seconde|Zentimeter pro Sekunde|Centímetros por segundo|秒速センチメートル|초당 센티미터
Kilometers per second|公里每秒|Kilómetros por segundo|Kilomètres par seconde|Kilometer pro Sekunde|Quilômetros por segundo|秒速キロメートル|초당 킬로미터
Meters per minute|公尺每分|Metros por minuto|Mètres par minute|Meter pro Minute|Metros por minuto|分速メートル|분당 미터
Miles per second|英里每秒|Millas por segundo|Milles par seconde|Meilen pro Sekunde|Milhas por segundo|秒速マイル|초당 마일
Speed of light in vacuum|真空光速|Velocidad de la luz en vacío|Vitesse de la lumière dans le vide|Lichtgeschwindigkeit im Vakuum|Velocidade da luz no vácuo|真空中の光速|진공에서의 빛의 속도
Inches per second|英吋每秒|Pulgadas por segundo|Pouces par seconde|Zoll pro Sekunde|Polegadas por segundo|秒速インチ|초당 인치
Feet per minute|英尺每分|Pies por minuto|Pieds par minute|Fuß pro Minute|Pés por minuto|分速フィート|분당 피트
Hours|小時|Horas|Heures|Stunden|Horas|時間|시간
Minutes|分鐘|Minutos|Minutes|Minuten|Minutos|分|분
Seconds|秒|Segundos|Secondes|Sekunden|Segundos|秒|초
Milliseconds|毫秒|Milisegundos|Millisecondes|Millisekunden|Milissegundos|ミリ秒|밀리초
Days|天|Días|Jours|Tage|Dias|日|일
Weeks|週|Semanas|Semaines|Wochen|Semanas|週間|주
Julian years|儒略年|Años julianos|Années juliennes|Julianische Jahre|Anos julianos|ユリウス年|율리우스년
Microseconds|微秒|Microsegundos|Microsecondes|Mikrosekunden|Microssegundos|マイクロ秒|마이크로초
Nanoseconds|奈秒|Nanosegundos|Nanosecondes|Nanosekunden|Nanossegundos|ナノ秒|나노초
Picoseconds|皮秒|Picosegundos|Picosecondes|Pikosekunden|Picossegundos|ピコ秒|피코초
Femtoseconds|飛秒|Femtosegundos|Femtosecondes|Femtosekunden|Femtossegundos|フェムト秒|펨토초
Mean Gregorian months|平均月|Meses gregorianos medios|Mois grégoriens moyens|Mittlere gregorianische Monate|Meses gregorianos médios|グレゴリオ暦の平均月|평균 그레고리력 월
Mean Gregorian years|平均年|Años gregorianos medios|Années grégoriennes moyennes|Mittlere gregorianische Jahre|Anos gregorianos médios|グレゴリオ暦の平均年|평균 그레고리력 년
Fortnights|兩週|Dos semanas|Deux semaines|Zwei Wochen|Duas semanas|2 週間|2주
Liters per 100 km|每百公里公升數|Litros por 100 km|Litres aux 100 km|Liter je 100 km|Litros por 100 km|100 km あたりのリットル|100km당 리터
Miles per US gallon|每美制加侖英里數|Millas por galón de EE. UU.|Milles par gallon US|Meilen je US-Gallone|Milhas por galão dos EUA|米ガロンあたりのマイル|미국 갤런당 마일
Miles per imperial gallon|每英制加侖英里數|Millas por galón imperial|Milles par gallon impérial|Meilen je britische Gallone|Milhas por galão imperial|英ガロンあたりのマイル|영국 갤런당 마일
Kilometers per liter|每公升公里數|Kilómetros por litro|Kilomètres par litre|Kilometer je Liter|Quilômetros por litro|リットルあたりのキロメートル|리터당 킬로미터
Liters per kilometer|每公里公升數|Litros por kilómetro|Litres par kilomètre|Liter je Kilometer|Litros por quilômetro|キロメートルあたりのリットル|킬로미터당 리터
Miles per liter|每公升英里數|Millas por litro|Milles par litre|Meilen je Liter|Milhas por litro|リットルあたりのマイル|리터당 마일
Kilometers per US gallon|每美制加侖公里數|Kilómetros por galón de EE. UU.|Kilomètres par gallon US|Kilometer je US-Gallone|Quilômetros por galão dos EUA|米ガロンあたりのキロメートル|미국 갤런당 킬로미터
Liters per 100 miles|每百英里公升數|Litros por 100 millas|Litres aux 100 milles|Liter je 100 Meilen|Litros por 100 milhas|100 マイルあたりのリットル|100마일당 리터
US gallons per 100 miles|每百英里美制加侖數|Galones US por 100 millas|Gallons US aux 100 milles|US-Gallonen je 100 Meilen|Galões dos EUA por 100 milhas|100 マイルあたりの米ガロン|100마일당 미국 갤런
Kilometers per imperial gallon|每英制加侖公里數|Kilómetros por galón imperial|Kilomètres par gallon impérial|Kilometer je britische Gallone|Quilômetros por galão imperial|英ガロンあたりのキロメートル|영국 갤런당 킬로미터
Meters per liter|每公升公尺數|Metros por litro|Mètres par litre|Meter je Liter|Metros por litro|リットルあたりのメートル|리터당 미터
Gigabytes|十億位元組|Gigabytes|Gigaoctets|Gigabyte|Gigabytes|ギガバイト|기가바이트
Megabytes|百萬位元組|Megabytes|Mégaoctets|Megabyte|Megabytes|メガバイト|메가바이트
Kilobytes|千位元組|Kilobytes|Kilooctets|Kilobyte|Kilobytes|キロバイト|킬로바이트
Bytes|位元組|Bytes|Octets|Byte|Bytes|バイト|바이트
Bits|位元|Bits|Bits|Bit|Bits|ビット|비트
Terabytes|兆位元組|Terabytes|Téraoctets|Terabyte|Terabytes|テラバイト|테라바이트
Gibibytes|二進制吉位元組|Gibibytes|Gibioctets|Gibibyte|Gibibytes|ギビバイト|기비바이트
Mebibytes|二進制百萬位元組|Mebibytes|Mébioctets|Mebibyte|Mebibytes|メビバイト|메비바이트
Kibibytes|二進制千位元組|Kibibytes|Kibioctets|Kibibyte|Kibibytes|キビバイト|키비바이트
Tebibytes|二進制兆位元組|Tebibytes|Tébioctets|Tebibyte|Tebibytes|テビバイト|테비바이트
Petabytes|千兆位元組|Petabytes|Pétaoctets|Petabyte|Petabytes|ペタバイト|페타바이트
Pebibytes|二進制千兆位元組|Pebibytes|Pébioctets|Pebibyte|Pebibytes|ペビバイト|페비바이트
Exabytes|百萬兆位元組|Exabytes|Exaoctets|Exabyte|Exabytes|エクサバイト|엑사바이트
Kilobits|千位元|Kilobits|Kilobits|Kilobit|Kilobits|キロビット|킬로비트
Megabits|百萬位元|Megabits|Mégabits|Megabit|Megabits|メガビット|메가비트
Gigabits|十億位元|Gigabits|Gigabits|Gigabit|Gigabits|ギガビット|기가비트
Bars|巴|Bares|Bars|Bar|Bares|バール|바
Pounds per square inch|磅每平方英吋|Libras por pulgada cuadrada|Livres par pouce carré|Pfund je Quadratzoll|Libras por polegada quadrada|重量ポンド毎平方インチ|제곱인치당 파운드
Pascals|帕斯卡|Pascales|Pascals|Pascal|Pascals|パスカル|파스칼
Kilopascals|千帕|Kilopascales|Kilopascals|Kilopascal|Quilopascals|キロパスカル|킬로파스칼
Megapascals|百萬帕|Megapascales|Mégapascals|Megapascal|Megapascals|メガパスカル|메가파스칼
Standard atmospheres|標準大氣壓|Atmósferas estándar|Atmosphères normales|Standardatmosphären|Atmosferas padrão|標準気圧|표준기압
Torr|托|Torr|Torr|Torr|Torr|トル|토르
Hectopascals|百帕|Hectopascales|Hectopascals|Hektopascal|Hectopascals|ヘクトパスカル|헥토파스칼
Millibars|毫巴|Milibares|Millibars|Millibar|Milibares|ミリバール|밀리바
Millimeters of mercury|毫米汞柱|Milímetros de mercurio|Millimètres de mercure|Millimeter Quecksilbersäule|Milímetros de mercúrio|水銀柱ミリメートル|수은주 밀리미터
Inches of mercury|英吋汞柱|Pulgadas de mercurio|Pouces de mercure|Zoll Quecksilbersäule|Polegadas de mercúrio|水銀柱インチ|수은주 인치
Gigapascals|吉帕|Gigapascales|Gigapascals|Gigapascal|Gigapascals|ギガパスカル|기가파스칼
Kilojoules|千焦耳|Kilojulios|Kilojoules|Kilojoule|Quilojoules|キロジュール|킬로줄
Kilocalories|千卡|Kilocalorías|Kilocalories|Kilokalorien|Quilocalorias|キロカロリー|킬로칼로리
Joules|焦耳|Julios|Joules|Joule|Joules|ジュール|줄
Thermochemical calories|卡路里|Calorías termoquímicas|Calories thermochimiques|Thermochemische Kalorien|Calorias termoquímicas|熱化学カロリー|열화학 칼로리
Watt-hours|瓦時|Vatios-hora|Wattheures|Wattstunden|Watts-hora|ワット時|와트시
Kilowatt-hours|千瓦時|Kilovatios-hora|Kilowattheures|Kilowattstunden|Quilowatts-hora|キロワット時|킬로와트시
Megajoules|百萬焦耳|Megajulios|Mégajoules|Megajoule|Megajoules|メガジュール|메가줄
British thermal units (IT)|英熱單位|Unidades térmicas británicas|Unités thermiques britanniques|Britische Wärmeeinheiten|Unidades térmicas britânicas|英国熱量単位|영국 열량 단위
Electronvolts|電子伏特|Electronvoltios|Électronvolts|Elektronenvolt|Elétron-volts|電子ボルト|전자볼트
Gigajoules|吉焦耳|Gigajulios|Gigajoules|Gigajoule|Gigajoules|ギガジュール|기가줄
Megawatt-hours|百萬瓦時|Megavatios-hora|Mégawattheures|Megawattstunden|Megawatts-hora|メガワット時|메가와트시
Ergs|爾格|Ergios|Ergs|Erg|Ergs|エルグ|에르그
Foot-pounds|英尺磅|Pies-libra|Pieds-livres|Fußpfund|Pés-libra|フィートポンド|피트파운드
Kilowatts|千瓦|Kilovatios|Kilowatts|Kilowatt|Quilowatts|キロワット|킬로와트
Mechanical horsepower|英制馬力|Caballos de fuerza|Chevaux mécaniques|Mechanische Pferdestärken|Cavalos mecânicos|英馬力|영국 마력
Watts|瓦特|Vatios|Watts|Watt|Watts|ワット|와트
Megawatts|百萬瓦|Megavatios|Mégawatts|Megawatt|Megawatts|メガワット|메가와트
Gigawatts|吉瓦|Gigavatios|Gigawatts|Gigawatt|Gigawatts|ギガワット|기가와트
Milliwatts|毫瓦|Milivatios|Milliwatts|Milliwatt|Miliwatts|ミリワット|밀리와트
Metric horsepower|公制馬力|Caballos de vapor|Chevaux-vapeur|Metrische Pferdestärken|Cavalos-vapor|仏馬力|미터 마력
BTU per hour (IT)|英熱單位每小時|BTU por hora|BTU par heure|BTU pro Stunde|BTU por hora|毎時 BTU|시간당 BTU
Kilojoules per hour|千焦耳每小時|Kilojulios por hora|Kilojoules par heure|Kilojoule pro Stunde|Quilojoules por hora|毎時キロジュール|시간당 킬로줄
Microwatts|微瓦|Microvatios|Microwatts|Mikrowatt|Microwatts|マイクロワット|마이크로와트
Kilocalories per hour|千卡每小時|Kilocalorías por hora|Kilocalories par heure|Kilokalorien pro Stunde|Quilocalorias por hora|毎時キロカロリー|시간당 킬로칼로리
Degrees|度|Grados|Degrés|Grad|Graus|度|도
Radians|弧度|Radianes|Radians|Radiant|Radianos|ラジアン|라디안
Gradians|百分度|Grados centesimales|Grades|Gon|Grados centesimais|グラード|그라드
Revolutions|圈|Vueltas|Tours|Umdrehungen|Voltas|回転|회전
Arcminutes|角分|Minutos de arco|Minutes d’arc|Bogenminuten|Minutos de arco|角分|각분
Arcseconds|角秒|Segundos de arco|Secondes d’arc|Bogensekunden|Segundos de arco|角秒|각초
NATO mils|密位|Milésimas OTAN|Millièmes OTAN|NATO-Strich|Milésimos OTAN|NATO ミル|나토 밀
Quadrants|象限|Cuadrantes|Quadrants|Quadranten|Quadrantes|象限|사분면
Millidegrees|毫度|Miligrados|Millidegrés|Milligrad|Miligraus|ミリ度|밀리도
Sextants|六分圓|Sextantes|Sextants|Sextanten|Sextantes|六分円|육분원
Octants|八分圓|Octantes|Octants|Oktanten|Octantes|八分円|팔분원
Hertz|赫茲|Hercios|Hertz|Hertz|Hertz|ヘルツ|헤르츠
Kilohertz|千赫|Kilohercios|Kilohertz|Kilohertz|Quilohertz|キロヘルツ|킬로헤르츠
Megahertz|百萬赫|Megahercios|Mégahertz|Megahertz|Megahertz|メガヘルツ|메가헤르츠
Gigahertz|吉赫|Gigahercios|Gigahertz|Gigahertz|Gigahertz|ギガヘルツ|기가헤르츠
Terahertz|太赫|Terahercios|Térahertz|Terahertz|Terahertz|テラヘルツ|테라헤르츠
Revolutions per minute|轉每分|Revoluciones por minuto|Tours par minute|Umdrehungen pro Minute|Rotações por minuto|毎分回転数|분당 회전수
Millihertz|毫赫|Milihercios|Millihertz|Millihertz|Milihertz|ミリヘルツ|밀리헤르츠
Beats per minute|拍每分|Pulsaciones por minuto|Battements par minute|Schläge pro Minute|Batidas por minuto|毎分拍数|분당 박자
Cycles per hour|週每小時|Ciclos por hora|Cycles par heure|Zyklen pro Stunde|Ciclos por hora|毎時サイクル数|시간당 주기
Microhertz|微赫|Microhercios|Microhertz|Mikrohertz|Microhertz|マイクロヘルツ|마이크로헤르츠
Cycles per day|週每天|Ciclos por día|Cycles par jour|Zyklen pro Tag|Ciclos por dia|毎日サイクル数|일일 주기
US cups|美制杯|Tazas de EE. UU.|Tasses US|US-Tassen|Xícaras dos EUA|米カップ|미국 컵
US tablespoons|美制湯匙|Cucharadas de EE. UU.|Cuillères à soupe US|US-Esslöffel|Colheres de sopa dos EUA|米大さじ|미국 큰술
US teaspoons|美制茶匙|Cucharaditas de EE. UU.|Cuillères à café US|US-Teelöffel|Colheres de chá dos EUA|米小さじ|미국 작은술
Metric cups|公制杯|Tazas métricas|Tasses métriques|Metrische Tassen|Xícaras métricas|メートル法カップ|미터법 컵
Metric tablespoons|公制湯匙|Cucharadas métricas|Cuillères à soupe métriques|Metrische Esslöffel|Colheres de sopa métricas|メートル法大さじ|미터법 큰술
Metric teaspoons|公制茶匙|Cucharaditas métricas|Cuillères à café métriques|Metrische Teelöffel|Colheres de chá métricas|メートル法小さじ|미터법 작은술
Imperial cups|英制杯|Tazas imperiales|Tasses impériales|Britische Tassen|Xícaras imperiais|英カップ|영국 컵
Imperial fluid ounces|英制液量盎司|Onzas líquidas imperiales|Onces liquides impériales|Britische Flüssigunzen|Onças fluidas imperiais|英液量オンス|영국 액량온스""".lineSequence().associate { row ->
        val fields = row.split('|')
        require(fields.size == languages.size + 1)
        fields[0] to fields.drop(1)
    }

    fun label(unit: Measure, language: AppLanguage?): String = when (language) {
        null, AppLanguage.EN -> unit.name
        AppLanguage.ZH -> unit.aliases.substringBefore(' ')
        else -> localized[unit.name]?.get(languages.indexOf(language)) ?: unit.name
    }

    internal fun aliases(unit: Measure) = localized[unit.name].orEmpty()
}
