// 21_mongodb_complaints.js: run in mongosh (docker exec -it mongo-sigdae mongosh)
db = db.getSiblingDB("sigdae_mapa");

// Inserción de un documento
db.complaints.insertOne({
  complaintId: 1001,
  sector: 57,
  status: "REGISTERED",
  description: "Cobro de cupos a bodega",
  location: { type: "Point", coordinates: [-77.0428, -12.0464] },
  alerts: [ { type: "COBRO_CUPO", at: ISODate("2026-03-10T14:30:00Z") } ],
  evidence: [ { kind: "FOTO", file: "ev-1001-1.jpg" } ]
})

// Índice geoespacial
db.complaints.createIndex({ location: "2dsphere" })

// Consulta: denuncias a menos de 500 m de un punto
db.complaints.find({
  location: { $near: {
    $geometry: { type: "Point", coordinates: [-77.0428, -12.0464] },
    $maxDistance: 500 } }
})
