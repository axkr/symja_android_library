{  
HypergeometricU(1,m_,z_/;!PossibleZeroQ(z)) := E^z*z^(1-m)*Gamma(-1+m, z),
HypergeometricU(1/2,1,z_) := (E^(z/2)*BesselK(0, z/2))/Sqrt(Pi) 
}