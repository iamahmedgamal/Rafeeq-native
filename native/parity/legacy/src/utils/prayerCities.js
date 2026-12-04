export const PRAYER_CITIES = [['Cairo','القاهرة'],['Giza','الجيزة'],['Alexandria','الإسكندرية'],['Dakahlia','الدقهلية (المنصورة)'],['Sharqia','الشرقية'],['Gharbia','الغربية'],['Menoufia','المنوفية'],['Beheira','البحيرة'],['Kafr El Sheikh','كفر الشيخ'],['Qalyubia','القليوبية'],['Damietta','دمياط'],['Port Said','بورسعيد'],['Ismailia','الإسماعيلية'],['Suez','السويس'],['Faiyum','الفيوم'],['Beni Suef','بني سويف'],['Minya','المنيا'],['Asyut','أسيوط'],['Sohag','سوهاج'],['Qena','قنا'],['Luxor','الأقصر'],['Aswan','أسوان'],['Red Sea','البحر الأحمر'],['New Valley','الوادي الجديد'],['Matrouh','مطروح'],['North Sinai','شمال سيناء'],['South Sinai','جنوب سيناء']]

export function prayerCityLabel(city) {
  return PRAYER_CITIES.find(([name])=>name===city)?.[1] || city || ''
}

// Governorate capital coordinates. Aladhan's name lookup returned a non-Egypt timezone for
// Faiyum and New Valley (checked 21 Nov 2026), so Egyptian governorates are queried by
// coordinates and the answer is rejected unless it is in Cairo time. Approximate city centres;
// prayer times differ by under a minute within a governorate city.
export const PRAYER_CITY_COORDS = {
  'Cairo':[30.0444,31.2357],'Giza':[30.0131,31.2089],'Alexandria':[31.2001,29.9187],
  'Dakahlia':[31.0409,31.3785],'Sharqia':[30.5877,31.5020],'Gharbia':[30.7865,31.0004],
  'Menoufia':[30.5524,31.0124],'Beheira':[31.0341,30.4682],'Kafr El Sheikh':[31.1107,30.9388],
  'Qalyubia':[30.4660,31.1848],'Damietta':[31.4165,31.8133],'Port Said':[31.2653,32.3019],
  'Ismailia':[30.5965,32.2715],'Suez':[29.9668,32.5498],'Faiyum':[29.3084,30.8428],
  'Beni Suef':[29.0661,31.0994],'Minya':[28.1099,30.7503],'Asyut':[27.1783,31.1859],
  'Sohag':[26.5591,31.6948],'Qena':[26.1551,32.7160],'Luxor':[25.6872,32.6396],
  'Aswan':[24.0889,32.8998],'Red Sea':[27.2579,33.8116],'New Valley':[25.4390,30.5586],
  'Matrouh':[31.3543,27.2373],'North Sinai':[31.1316,33.7984],'South Sinai':[28.2418,33.6226]
}
