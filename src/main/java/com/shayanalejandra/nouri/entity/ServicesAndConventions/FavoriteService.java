package com.shayanalejandra.nouri.entity.ServicesAndConventions;

import com.shayanalejandra.nouri.entity.ClientAndOrders.Favorite;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FavoriteService {
    public void addFavorite(String clientId, String branchId){
        Favorite newFavorite = new Favorite(clientId, branchId);
    }
    public void removeFavorite(String clientId, String branchId){
        //find in list of favorites of that client the branch id and delete it ig
    }
}
