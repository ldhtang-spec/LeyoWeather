// node tools/geonames.cjs path/to/CN.txt
// Chinese place-name subset, GeoNames CC BY 4.0, https://www.geonames.org/export/
const fs=require('fs')
const points=fs.readFileSync(process.argv[2],'utf8').split('\n')
.filter(l=>/\t(ADM[123]|PPLA[234])\tCN\t/.test(l)).map(l=>l.split('\t'))
const labels=(v)=>v[3].split(',').filter(n=>/^[\u3400-\u9fff]+$/.test(n))
const cities=new Map(), rows=[]
for(const v of points)if(v[7]==='ADM2'){
 let names=labels(v), name=names.find(n=>/市$|州$|地区$|盟$/.test(n))||names[0]
 if(name)cities.set(v[10]+':'+v[11],name)
}
for(const v of points){
 let city=cities.get(v[10]+':'+v[11]), names=labels(v)
 if(!city)continue
 let area=names.find(n=>n!==city&&/(区|县|旗|市)$/.test(n))||''
 let town=names.find(n=>/(街道|镇|乡|苏木)$/.test(n))||''
 if(v[7]==='ADM1'||v[7]==='ADM2'&&!city.endsWith('市')||!area&&!town&&v[7]!=='ADM2')continue
 rows.push([Math.round(+v[4]*1e5),Math.round(+v[5]*1e5),city,area,town])
}
rows.sort((a,b)=>a[0]-b[0])
let out=[]
for(const [x,y,...s] of rows){
 let label=Buffer.from(s.join('|')),b=Buffer.alloc(10)
 b.writeInt32BE(x);b.writeInt32BE(y,4);b.writeUInt16BE(label.length,8)
 out.push(b,label)
}
fs.mkdirSync('app/src/main/assets',{recursive:true})
fs.writeFileSync('app/src/main/assets/places.bin',Buffer.concat(out))
console.log(rows.length)
